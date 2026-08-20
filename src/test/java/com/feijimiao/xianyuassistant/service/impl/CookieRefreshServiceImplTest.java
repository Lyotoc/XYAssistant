package com.feijimiao.xianyuassistant.service.impl;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.feijimiao.xianyuassistant.entity.XianyuCookie;
import com.feijimiao.xianyuassistant.mapper.XianyuAccountMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuCookieMapper;
import com.feijimiao.xianyuassistant.service.OperationLogService;
import com.feijimiao.xianyuassistant.utils.SessionCookieJar;
import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.slf4j.LoggerFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Cookie刷新服务单元测试
 *
 * 回归场景：hasLogin明确返回登录态失效(resultCode=100)时，
 * 标记cookie_status=2必须是行级更新（eq id），且带cookieText乐观锁——
 * 若用户在检查期间手动提交了新Cookie（/updateCookie），基于旧Cookie的
 * 失效判定不得覆盖用户刚刷新的Cookie。
 */
@DisplayName("Cookie刷新服务单元测试")
class CookieRefreshServiceImplTest {

    private static final Long ACCOUNT_ID = 3L;
    private static final Long ROW_ID = 1L;
    private static final String OLD_COOKIE = "cookie2=old; _m_h5_tk=tk_123; unb=12345";
    private static final String EXPIRED_RESPONSE =
            "{\"content\":{\"success\":true,\"data\":{\"resultCode\":100,\"titleMsg\":\"登录态已失效，请重新登录\"}}}";

    private CookieRefreshServiceImpl service;
    private XianyuCookieMapper cookieMapper;
    private XianyuAccountMapper accountMapper;
    private OperationLogService operationLogService;
    private Logger serviceLogger;
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeAll
    static void initMybatisPlusTableInfo() {
        // 纯单元测试没有MyBatis启动过程，LambdaUpdateWrapper.set()会即时解析lambda列名，
        // 需手动初始化实体TableInfo（生产环境由MyBatis-Plus启动时自动完成）
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), XianyuCookie.class);
    }

    @BeforeEach
    void setUp() {
        service = new CookieRefreshServiceImpl();
        cookieMapper = mock(XianyuCookieMapper.class);
        accountMapper = mock(XianyuAccountMapper.class);
        operationLogService = mock(OperationLogService.class);
        ReflectionTestUtils.setField(service, "cookieMapper", cookieMapper);
        ReflectionTestUtils.setField(service, "accountMapper", accountMapper);
        ReflectionTestUtils.setField(service, "operationLogService", operationLogService);

        serviceLogger = (Logger) LoggerFactory.getLogger(CookieRefreshServiceImpl.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        serviceLogger.addAppender(logAppender);
    }

    @AfterEach
    void tearDown() {
        serviceLogger.detachAppender(logAppender);
    }

    @Test
    @DisplayName("hasLogin返回100 - 仅在当前行上标记Cookie状态为2")
    void hasLogin_returns100_setsCookieStatus2_onCurrentRowOnly() throws Exception {
        XianyuCookie row = currentRow();
        when(cookieMapper.selectOne(any())).thenReturn(row);
        when(cookieMapper.update(isNull(), any())).thenReturn(1);

        try (MockedConstruction<SessionCookieJar> ignored = mockExpiredCookieJarConstruction()) {
            boolean result = service.checkLoginStatus(ACCOUNT_ID);

            assertFalse(result);
        }

        LambdaUpdateWrapper<XianyuCookie> wrapper = captureSingleUpdateWrapper();
        String where = wrapper.getCustomSqlSegment();
        Map<String, Object> params = wrapper.getParamNameValuePairs();

        // 行级更新：WHERE 必须按主键 id 限定，而不是按 xianyu_account_id 裸写
        assertTrue(where.contains("id ="), "更新必须按行主键id限定: " + where);
        // 乐观锁：WHERE 必须带上读取时的 cookieText
        assertTrue(where.contains("cookie_text ="), "更新必须带cookieText乐观锁条件: " + where);
        assertTrue(params.containsValue(ROW_ID), "WHERE参数必须包含当前行id");
        assertTrue(params.containsValue(OLD_COOKIE), "WHERE参数必须包含读取时的cookieText");
        // SET 必须包含 cookie_status=2
        assertTrue(wrapper.getSqlSet().contains("cookie_status"), "SET必须包含cookie_status");
        assertTrue(params.containsValue(2), "SET参数必须包含状态2(过期)");
    }

    @Test
    @DisplayName("hasLogin返回100 - 宽限期内用户已更新Cookie时不覆盖")
    void hasLogin_returns100_doesNotOverwriteUserUpdatedCookieInGraceWindow() throws Exception {
        XianyuCookie row = currentRow();
        when(cookieMapper.selectOne(any())).thenReturn(row);
        // 模拟用户已在检查期间手动更新Cookie：DB中cookieText已变，
        // 乐观锁条件(id + cookieText)不再匹配，更新影响0行
        when(cookieMapper.update(isNull(), any())).thenReturn(0);

        try (MockedConstruction<SessionCookieJar> ignored = mockExpiredCookieJarConstruction()) {
            boolean result = service.checkLoginStatus(ACCOUNT_ID);

            assertFalse(result);
        }

        // 只尝试了一次带乐观锁的更新，影响0行即放弃，不再有任何兜底裸写
        LambdaUpdateWrapper<XianyuCookie> wrapper = captureSingleUpdateWrapper();
        String where = wrapper.getCustomSqlSegment();
        assertTrue(where.contains("id ="), "更新必须按行主键id限定: " + where);
        assertTrue(where.contains("cookie_text ="), "更新必须带cookieText乐观锁条件: " + where);

        // 跳过过期标记时必须留下INFO日志，便于排查竞态
        boolean skippedLog = logAppender.list.stream()
                .anyMatch(event -> event.getFormattedMessage()
                        .contains("Cookie has been refreshed by user, skip stale expiry marking"));
        assertTrue(skippedLog, "乐观锁未命中时必须记录skip日志");
    }

    /**
     * 构造当前DB中的Cookie行（调度器在hasLogin检查前读取到的快照）
     */
    private XianyuCookie currentRow() {
        XianyuCookie row = new XianyuCookie();
        row.setId(ROW_ID);
        row.setXianyuAccountId(ACCOUNT_ID);
        row.setCookieText(OLD_COOKIE);
        row.setCookieStatus(1);
        return row;
    }

    /**
     * 拦截 SessionCookieJar 构造并返回mock的OkHttp链路，
     * 使hasLogin得到固定的"登录态失效(resultCode=100)"响应，不走真实网络。
     */
    private MockedConstruction<SessionCookieJar> mockExpiredCookieJarConstruction() throws Exception {
        Response response = mock(Response.class);
        when(response.isSuccessful()).thenReturn(true);
        when(response.body()).thenReturn(
                ResponseBody.create(EXPIRED_RESPONSE, MediaType.parse("application/json")));

        Call call = mock(Call.class);
        when(call.execute()).thenReturn(response);

        OkHttpClient httpClient = mock(OkHttpClient.class);
        when(httpClient.newCall(any())).thenReturn(call);

        return mockConstruction(SessionCookieJar.class,
                (mock, context) -> when(mock.createHttpClient()).thenReturn(httpClient));
    }

    /**
     * 捕获失效标记路径上唯一一次 update 调用的 Wrapper
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private LambdaUpdateWrapper<XianyuCookie> captureSingleUpdateWrapper() {
        ArgumentCaptor<LambdaUpdateWrapper> captor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(cookieMapper, times(1)).update(isNull(), captor.capture());
        return captor.getValue();
    }
}
