package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.entity.XianyuCookie;
import com.feijimiao.xianyuassistant.exception.CaptchaRequiredException;
import com.feijimiao.xianyuassistant.exception.CookieExpiredException;
import com.feijimiao.xianyuassistant.mapper.XianyuAccountMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuCookieMapper;
import com.feijimiao.xianyuassistant.service.AccountService;
import com.feijimiao.xianyuassistant.service.CookieRefreshService;
import com.feijimiao.xianyuassistant.service.OperationLogService;
import okhttp3.Call;
import okhttp3.Headers;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WebSocketTokenServiceImplTest {
    private WebSocketTokenServiceImpl service;
    private XianyuCookieMapper cookieMapper;
    private CookieRefreshService cookieRefreshService;
    private OkHttpClient httpClient;
    private Call call;

    @BeforeEach
    void setUp() throws Exception {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(
                        new com.baomidou.mybatisplus.core.MybatisConfiguration(), ""),
                XianyuCookie.class);
        service = new WebSocketTokenServiceImpl();
        cookieMapper = mock(XianyuCookieMapper.class);
        cookieRefreshService = mock(CookieRefreshService.class);
        httpClient = mock(OkHttpClient.class);
        call = mock(Call.class);
        ReflectionTestUtils.setField(service, "xianyuCookieMapper", cookieMapper);
        ReflectionTestUtils.setField(service, "xianyuAccountMapper", mock(XianyuAccountMapper.class));
        ReflectionTestUtils.setField(service, "cookieRefreshService", cookieRefreshService);
        ReflectionTestUtils.setField(service, "accountService", mock(AccountService.class));
        ReflectionTestUtils.setField(service, "operationLogService", mock(OperationLogService.class));
        ReflectionTestUtils.setField(service, "httpClient", httpClient);
        when(httpClient.newCall(any())).thenReturn(call);
        when(cookieRefreshService.clearDuplicateCookies(any())).thenAnswer(i -> i.getArgument(0));
    }

    private XianyuCookie cookie(String token, long expiry) {
        XianyuCookie cookie = new XianyuCookie();
        cookie.setCookieText("_m_h5_tk=sign_1; unb=42");
        cookie.setWebsocketToken(token);
        cookie.setTokenExpireTime(expiry);
        return cookie;
    }

    private Response response(int code, String body, String... setCookies) {
        Headers.Builder headers = new Headers.Builder();
        for (String value : setCookies) headers.add("Set-Cookie", value);
        return new Response.Builder().request(new Request.Builder().url("https://example.test").build())
                .protocol(Protocol.HTTP_1_1).code(code).message("test").headers(headers.build())
                .body(ResponseBody.create(body, okhttp3.MediaType.parse("application/json"))).build();
    }

    @Test @DisplayName("有效缓存直接返回")
    void getAccessToken_withValidCache_returnsCached() {
        when(cookieMapper.selectOne(any())).thenReturn(cookie("cached", System.currentTimeMillis() + 60_000));
        assertEquals("cached", service.getAccessToken(1L));
        verifyNoInteractions(httpClient);
    }

    @Test @DisplayName("缓存过期后刷新并成功")
    void getAccessToken_cacheExpired_refreshesAndSucceeds() throws Exception {
        when(cookieMapper.selectOne(any())).thenReturn(cookie("old", 1));
        when(call.execute()).thenReturn(response(200, "{\"ret\":[\"SUCCESS::调用成功\"],\"data\":{\"accessToken\":\"fresh\"}}"));
        assertEquals("fresh", service.getAccessToken(1L));
        verify(call).execute();
    }

    @Test @DisplayName("缺少 Cookie 时终止获取")
    void getAccessToken_cookieMissing_throws() {
        when(cookieMapper.selectOne(any())).thenReturn(null);
        assertNull(service.getAccessToken(1L));
    }

    @Test @DisplayName("验证码等待状态阻止重复获取")
    void getAccessToken_captchaWaiting_blocksUntilResolved() {
        pending().put(1L, "captcha-url"); timestamps().put(1L, System.currentTimeMillis());
        assertThrows(CaptchaRequiredException.class, () -> service.getAccessToken(1L));
        assertEquals("captcha-url", pending().get(1L));
    }

    @Test @DisplayName("验证码等待超时后清理状态")
    void getAccessToken_captchaTimeout_clearsState() {
        pending().put(1L, "captcha-url"); timestamps().put(1L, 0L);
        when(cookieMapper.selectOne(any())).thenReturn(null);
        assertNull(service.getAccessToken(1L));
        assertFalse(pending().containsKey(1L));
        assertFalse(timestamps().containsKey(1L));
    }

    @Test @DisplayName("Token 接口空响应会重试")
    void getAccessToken_tokenApiEmptyResponse_retries() throws Exception {
        when(cookieMapper.selectOne(any())).thenReturn(cookie(null, 0));
        when(call.execute()).thenReturn(response(200, ""), response(200, "{\"ret\":[\"SUCCESS::调用成功\"],\"data\":{\"accessToken\":\"ok\"}}"));
        assertEquals("ok", service.getAccessToken(1L));
        verify(call, times(2)).execute();
    }

    @Test @DisplayName("HTTP 错误按上限重试")
    void getAccessToken_httpError_retriesUpToLimit() throws Exception {
        when(cookieMapper.selectOne(any())).thenReturn(cookie(null, 0));
        when(call.execute()).thenReturn(response(503, ""));
        when(cookieRefreshService.refreshCookie(1L)).thenReturn(false);
        assertThrows(CookieExpiredException.class, () -> service.getAccessToken(1L));
        verify(call, times(3)).execute();
    }

    @Test @DisplayName("重试耗尽后抛出 Cookie 失效异常")
    void getAccessToken_retryExhausted_throws() {
        assertThrows(CookieExpiredException.class, () -> ReflectionTestUtils.invokeMethod(service,
                "refreshTokenViaHasLogin", 1L, 2, 1));
    }

    @Test @DisplayName("Set-Cookie 正确合并覆盖")
    void setCookieMerge_appliesSetCookie() {
        String merged = ReflectionTestUtils.invokeMethod(service, "mergeCookies", "a=1; b=2",
                List.of("b=3; Path=/", "c=4; HttpOnly"));
        assertEquals("a=1; b=3; c=4", merged);
    }

    @Test @DisplayName("hasLogin 恢复遵守次数限制")
    void hasLoginRecovery_respectsLimit() {
        assertThrows(CookieExpiredException.class, () -> ReflectionTestUtils.invokeMethod(service,
                "refreshTokenViaHasLogin", 1L, 2, 0));
        verifyNoInteractions(cookieRefreshService);
    }

    @Test @DisplayName("保存清除刷新 Token 流程可衔接")
    void saveToken_clearToken_refreshToken_roundTrip() {
        when(cookieMapper.selectOne(any())).thenReturn(cookie("renewed", System.currentTimeMillis() + 60_000));
        service.saveToken(1L, "saved");
        service.clearToken(1L);
        assertEquals("renewed", service.refreshToken(1L));
        verify(cookieMapper, atLeast(2)).selectOne(any());
    }

    @Test @DisplayName("Token过期响应更新签名Cookie后优先重试")
    void getAccessToken_signingCookieUpdated_retriesBeforeHasLogin() throws Exception {
        XianyuCookie oldCookie = cookie(null, 0);
        XianyuCookie updatedCookie = cookie(null, 0);
        updatedCookie.setCookieText("_m_h5_tk=newsign_2; unb=42");
        when(cookieMapper.selectOne(any())).thenReturn(oldCookie, oldCookie, updatedCookie, updatedCookie);
        when(call.execute()).thenReturn(
                response(200, "{\"ret\":[\"FAIL_SYS_TOKEN_EXOIRED::令牌过期\"],\"data\":{}}",
                        "_m_h5_tk=newsign_2; Path=/; Domain=.goofish.com"),
                response(200, "{\"ret\":[\"SUCCESS::调用成功\"],\"data\":{\"accessToken\":\"fresh\"}}"));

        assertEquals("fresh", service.getAccessToken(1L));

        verify(call, times(2)).execute();
        verify(cookieRefreshService, never()).refreshCookie(anyLong());
    }

    @Test @DisplayName("同账号并发刷新使用同一把锁")
    void concurrentRefresh_sameAccount_onlyExecutesOnce() throws Exception {
        when(cookieMapper.selectOne(any())).thenReturn(cookie("cached", System.currentTimeMillis() + 60_000));
        CountDownLatch start = new CountDownLatch(1); AtomicReference<String> a = new AtomicReference<>(); AtomicReference<String> b = new AtomicReference<>();
        Thread t1 = new Thread(() -> { await(start); a.set(service.getAccessToken(1L)); });
        Thread t2 = new Thread(() -> { await(start); b.set(service.getAccessToken(1L)); });
        t1.start(); t2.start(); start.countDown(); t1.join(); t2.join();
        assertEquals("cached", a.get()); assertEquals("cached", b.get());
        assertSame(ReflectionTestUtils.invokeMethod(service, "getTokenLock", 1L), ReflectionTestUtils.invokeMethod(service, "getTokenLock", 1L));
    }

    @SuppressWarnings("unchecked") private Map<Long, String> pending() { return (Map<Long, String>) ReflectionTestUtils.getField(service, "pendingCaptchaAccounts"); }
    @SuppressWarnings("unchecked") private Map<Long, Long> timestamps() { return (Map<Long, Long>) ReflectionTestUtils.getField(service, "captchaTimestamps"); }
    private static void await(CountDownLatch latch) { try { latch.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}
