package com.feijimiao.xianyuassistant.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.feijimiao.xianyuassistant.constants.OperationConstants;
import com.feijimiao.xianyuassistant.entity.XianyuAccount;
import com.feijimiao.xianyuassistant.entity.XianyuCookie;
import com.feijimiao.xianyuassistant.mapper.XianyuAccountMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuCookieMapper;
import com.feijimiao.xianyuassistant.service.CookieRefreshService;
import com.feijimiao.xianyuassistant.service.OperationLogService;
import com.feijimiao.xianyuassistant.utils.SessionCookieJar;
import com.feijimiao.xianyuassistant.utils.XianyuSignUtils;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;

import com.feijimiao.xianyuassistant.service.BrowserCookieKeepAliveService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import com.feijimiao.xianyuassistant.exception.CaptchaRequiredException;
import com.feijimiao.xianyuassistant.service.NotificationService;
import static com.feijimiao.xianyuassistant.constants.OperationConstants.Type.VERIFY;
import static com.feijimiao.xianyuassistant.constants.OperationConstants.Module.COOKIE;
import static com.feijimiao.xianyuassistant.constants.OperationConstants.Status.FAIL;
import static com.feijimiao.xianyuassistant.constants.OperationConstants.TargetType.COOKIE;
import static com.feijimiao.xianyuassistant.constants.OperationConstants.Type.UPDATE;
import static com.feijimiao.xianyuassistant.constants.OperationConstants.Status.SUCCESS;
import static com.feijimiao.xianyuassistant.constants.OperationConstants.Type.REFRESH;
import static com.feijimiao.xianyuassistant.constants.OperationConstants.Module.ACCOUNT;
import static com.feijimiao.xianyuassistant.constants.OperationConstants.TargetType.ACCOUNT;

/**
 * Cookie刷新服务实现
 * 参考Python代码的Cookie刷新逻辑
 *
 * 核心改进（对齐Python的requests.Session行为）：
 * 1. 使用SessionCookieJar自动管理Cookie（模拟requests.Session）
 *    - OkHttp自动解析响应Set-Cookie并合并到jar
 *    - 后续请求自动携带最新Cookie，无需手动设置Cookie头
 * 2. 保留最新策略：新Cookie值覆盖旧Cookie
 * 3. 添加并发锁，防止多线程同时刷新同一账号的Cookie
 */
@Slf4j
@Service
public class CookieRefreshServiceImpl implements CookieRefreshService {
    private static final String HAS_LOGIN_URL = "https://passport.goofish.com/newlogin/hasLogin.do";

    /**
     * 业务API保活端点：mtop.taobao.idlemessage.pc.loginuser.get
     * 对齐 Python goofish_apis.py XianyuApis.refresh_token
     * 服务端响应 Set-Cookie 以延长会话寿命，比 hasLogin.do 适合做保活。
     */
    private static final String REFRESH_TOKEN_URL = "https://h5api.m.goofish.com/h5/mtop.taobao.idlemessage.pc.loginuser.get/1.0/";

    @Autowired
    private XianyuCookieMapper cookieMapper;

    @Autowired
    private XianyuAccountMapper accountMapper;

    @Autowired
    private OperationLogService operationLogService;

    @Autowired(required = false)
    private NotificationService notificationService;

    @Autowired(required = false)
    private BrowserCookieKeepAliveService browserCookieKeepAliveService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final Map<Long, Object> refreshLocks = new ConcurrentHashMap<>();

    private static final int REFRESH_FAILURE_THRESHOLD = 2;
    private final Map<Long, Integer> consecutiveRefreshFailures = new ConcurrentHashMap<>();

    /**
     * 每个账号最近一次浏览器保活成功的时间戳，用于冷却窗口判定
     */
    private final Map<Long, Long> lastBrowserRefreshTime = new ConcurrentHashMap<>();

    /**
     * 浏览器保活冷却窗口（毫秒）：窗口内重复触发直接复用最近的成功结果，避免高频驱动浏览器被风控
     */
    private long browserRefreshCooldownMillis = 5 * 60 * 1000L;

    public CookieRefreshServiceImpl() {
    }

    /**
     * 获取账号级别的锁对象
     */
    private Object getRefreshLock(Long accountId) {
        return refreshLocks.computeIfAbsent(accountId, k -> new Object());
    }

    @Override
    public boolean checkLoginStatus(Long accountId) {
        synchronized (getRefreshLock(accountId)) {
            return doCheckLoginStatus(accountId, true); // 记录操作日志
        }
    }

    @Override
    public boolean checkLoginStatusQuietly(Long accountId) {
        synchronized (getRefreshLock(accountId)) {
            return doCheckLoginStatus(accountId, false); // 不记录操作日志
        }
    }

    /**
     * 执行hasLogin检查（带重试机制）
     * 参考Python XianyuApis.hasLogin方法
     *
     * 核心改造：使用SessionCookieJar自动管理Cookie + 添加重试机制
     * - OkHttp自动从CookieJar加载Cookie，无需手动设置Cookie头
     * - OkHttp自动解析响应Set-Cookie并回调saveFromResponse
     * - hasLogin成功后从jar获取更新后的Cookie持久化到数据库
     * - 最多重试2次（retry_count < 2），与Python一致
     * 
     * @param accountId 账号ID
     * @param logOperation 是否记录操作日志（true=主动保活，false=被动检查）
     */
    private boolean doCheckLoginStatus(Long accountId, boolean logOperation) {
        return doCheckLoginStatusWithRetry(accountId, 0, logOperation);
    }

    /**
     * 执行hasLogin检查（带重试计数）
     * 参考Python: hasLogin(retry_count=0)
     * 
     * @param accountId 账号ID
     * @param retryCount 重试次数
     * @param logOperation 是否记录操作日志
     */
    private boolean doCheckLoginStatusWithRetry(Long accountId, int retryCount, boolean logOperation) {
        if (retryCount >= 2) {
            log.error("【账号{}】Login检查失败，重试次数过多", accountId);
            return false;
        }

        try {
            String logPrefix = logOperation ? "主动保活" : "被动检查";
            log.info("【账号{}】开始{}登录状态... (重试次数: {}/2)", accountId, logPrefix, retryCount);

            XianyuCookie cookie = cookieMapper.selectOne(
                    new LambdaQueryWrapper<XianyuCookie>()
                            .eq(XianyuCookie::getXianyuAccountId, accountId)
                            .orderByDesc(XianyuCookie::getCreatedTime)
                            .last("LIMIT 1")
            );

            if (cookie == null || cookie.getCookieText() == null) {
                log.warn("【账号{}】未找到Cookie", accountId);
                return false;
            }

            String oldCookieStr = cookie.getCookieText();
            Map<String, String> cookies = XianyuSignUtils.parseCookies(oldCookieStr);

            SessionCookieJar cookieJar = new SessionCookieJar(oldCookieStr);

            FormBody.Builder formBuilder = new FormBody.Builder();
            formBuilder.add("appName", "xianyu");
            formBuilder.add("fromSite", "77");
            formBuilder.add("hid", cookies.getOrDefault("unb", ""));
            formBuilder.add("ltl", "true");
            formBuilder.add("appEntrance", "web");
            formBuilder.add("_csrf_token", cookies.getOrDefault("XSRF-TOKEN", ""));
            formBuilder.add("umidToken", "");
            formBuilder.add("hsiz", cookies.getOrDefault("cookie2", ""));
            formBuilder.add("bizParams", "taobaoBizLoginFrom=web");
            formBuilder.add("mainPage", "false");
            formBuilder.add("isMobile", "false");
            formBuilder.add("lang", "zh_CN");
            formBuilder.add("returnUrl", "");
            formBuilder.add("isIframe", "true");
            formBuilder.add("documentReferer", "https://www.goofish.com/");
            formBuilder.add("defaultView", "hasLogin");
            formBuilder.add("umidTag", "SERVER");
            formBuilder.add("deviceId", cookies.getOrDefault("cna", ""));

            Request request = new Request.Builder()
                    .url(HAS_LOGIN_URL)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                    .header("Accept", "application/json, text/plain, */*")
                    .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                    .header("Referer", "https://passport.goofish.com/")
                    .header("Origin", "https://passport.goofish.com")
                    .post(formBuilder.build())
                    .build();

            OkHttpClient httpClient = cookieJar.createHttpClient();

            try (Response response = httpClient.newCall(request).execute()) {
                if (!response.isSuccessful()) {
                    log.warn("【账号{}】检查登录状态失败: HTTP {}, 准备重试... (重试次数: {}/2)", 
                            accountId, response.code(), retryCount + 1);
                    Thread.sleep(500);
                    return doCheckLoginStatusWithRetry(accountId, retryCount + 1, logOperation);
                }

                String responseBody = response.body().string();
                log.debug("【账号{}】hasLogin响应: {}", accountId, responseBody);

                // 检测风控（参考Python实现）
                boolean isRiskControl = responseBody != null && (
                    responseBody.contains("RGV587_ERROR") ||
                    responseBody.contains("被挤爆啦") ||
                    responseBody.contains("FAIL_SYS_RGV587_ERROR"));

                if (isRiskControl) {
                    log.error("【账号{}】❌ hasLogin触发风控: {}", accountId, responseBody);
                    log.error("【账号{}】系统目前无法自动解决，请进入闲鱼网页版-点击消息-过滑块-复制最新的Cookie", accountId);
                    
                    // 标记为失效（风控），仅更新本次读取到的行
                    cookieMapper.update(null,
                            new LambdaUpdateWrapper<XianyuCookie>()
                                    .eq(XianyuCookie::getId, cookie.getId())
                                    .set(XianyuCookie::getCookieStatus, 3) // 3表示失效（风控）
                    );

                    // 记录操作日志
                    operationLogService.log(accountId,
                            OperationConstants.Type.VERIFY,
                            OperationConstants.Module.COOKIE,
                            "hasLogin触发风控验证，需要人工处理滑块",
                            OperationConstants.Status.FAIL,
                            OperationConstants.TargetType.COOKIE,
                            String.valueOf(accountId),
                            null, null, "触发风控", null);

                    // 发送通知（统一入口：写日志+分发渠道+SSE推送）
                    try {
                        XianyuAccount account = accountMapper.selectById(accountId);
                        String accountNote = account != null ? account.getAccountNote() : null;
                        if (notificationService != null) {
                            notificationService.emitEvent("captcha", "触发风控验证",
                                    "账号 " + (accountNote != null ? accountNote : accountId.toString()) + " hasLogin时触发风控验证",
                                    "accountId:" + accountId);
                        }
                    } catch (Exception e) {
                        log.error("【账号{}】发送风控验证通知失败", accountId, e);
                    }

                    throw new CaptchaRequiredException(
                        "触发风控，请进入闲鱼网页版过滑块后更新Cookie");
                }

                @SuppressWarnings("unchecked")
                Map<String, Object> responseMap = objectMapper.readValue(responseBody, Map.class);

                @SuppressWarnings("unchecked")
                Map<String, Object> content = (Map<String, Object>) responseMap.get("content");

                // 重要：content.success=true 只表示 hasLogin 这个 HTTP 调用返回了合法的响应信封，
                // 并不代表用户登录态有效。真正的登录态在 content.data 里（resultCode / titleMsg）。
                // 历史Bug：把接口调用成功误判成登录有效，导致对已过期Cookie的token刷新无限空转。
                boolean loginValid = false;
                if (content != null && Boolean.TRUE.equals(content.get("success"))) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> data = (Map<String, Object>) content.get("data");
                    String titleMsg = data != null && data.get("titleMsg") != null
                            ? String.valueOf(data.get("titleMsg")) : null;
                    Object resultCode = data != null ? data.get("resultCode") : null;

                    // 登录态失效的明确信号：titleMsg 含"失效"/"重新登录"，或 resultCode 非 0（100=登录态失效）
                    boolean loginExpired = (titleMsg != null
                            && (titleMsg.contains("失效") || titleMsg.contains("重新登录")))
                        || (resultCode != null && !"0".equals(String.valueOf(resultCode)));

                    if (loginExpired) {
                        // 服务端已明确返回登录态失效（resultCode=100/titleMsg 含"失效"），这是终态：
                        // 重试只会得到同样的答复。立即把 cookie_status 置为 2(过期) + 发通知，
                        // 避免业务接口继续用失效Cookie死循环（日志曾出现连续1757次空转）。
                        log.warn("【账号{}】⚠️ 登录态已确认失效: resultCode={}, titleMsg={}，Cookie标记为过期(2)，停止重试",
                                accountId, resultCode, titleMsg);
                        Integer oldStatus = cookie.getCookieStatus();
                        try {
                            String updatedTime = java.time.LocalDateTime.now().format(
                                    java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
                            // 行级更新 + cookieText乐观锁：若用户在本检查期间手动更新过Cookie
                            // （cookieText已变化），本次基于旧Cookie的失效判定不得覆盖用户的新Cookie
                            int affected = cookieMapper.update(null,
                                    new LambdaUpdateWrapper<XianyuCookie>()
                                            .eq(XianyuCookie::getId, cookie.getId())
                                            .eq(XianyuCookie::getCookieText, cookie.getCookieText())
                                            .set(XianyuCookie::getCookieStatus, 2)
                                            .set(XianyuCookie::getUpdatedTime, updatedTime));
                            if (affected == 0) {
                                log.info("【账号{}】Cookie has been refreshed by user, skip stale expiry marking", accountId);
                            }
                        } catch (Exception ex) {
                            log.error("【账号{}】标记Cookie为过期(2)失败", accountId, ex);
                        }
                        // 失效终态已确定，重置失败计数器，避免再叠到几千次
                        consecutiveRefreshFailures.remove(accountId);

                        // 仅当从有效(1/null)首次切到过期(2)时发通知，避免重复打扰
                        if (notificationService != null && (oldStatus == null || oldStatus == 1)) {
                            try {
                                XianyuAccount account = accountMapper.selectById(accountId);
                                String accountNote = account != null && account.getAccountNote() != null
                                        && !account.getAccountNote().isEmpty()
                                        ? account.getAccountNote() : accountId.toString();
                                notificationService.emitEvent("cookie_expire", "Cookie过期",
                                        "账号 " + accountNote + " 的登录态已失效，自动续期不可用，请重新扫码登录或更新Cookie",
                                        "accountId:" + accountId);
                            } catch (Exception ne) {
                                log.warn("【账号{}】发送Cookie过期通知失败", accountId, ne);
                            }
                        }

                        if (logOperation) {
                            operationLogService.log(accountId,
                                    OperationConstants.Type.VERIFY,
                                    OperationConstants.Module.COOKIE,
                                    "登录态已失效，Cookie已标记为过期，请重新扫码登录或更新Cookie",
                                    OperationConstants.Status.FAIL,
                                    OperationConstants.TargetType.COOKIE,
                                    String.valueOf(accountId),
                                    null, null, "登录态明确失效(resultCode=" + resultCode + ")", null);
                        }
                        return false;
                    } else {
                        log.info("【账号{}】✅ 登录状态有效", accountId);
                        loginValid = true;
                    }
                }

                if (loginValid) {

                    String newCookieStr = cookieJar.getCookieString();
                    boolean cookieChanged = !newCookieStr.equals(oldCookieStr);

                    if (cookieChanged) {
                        Map<String, String> oldCookieMap = XianyuSignUtils.parseCookies(oldCookieStr);
                        Map<String, String> newCookieMap = XianyuSignUtils.parseCookies(newCookieStr);
                        String oldMh5tk = oldCookieMap.get("_m_h5_tk");
                        String newMh5tk = newCookieMap.get("_m_h5_tk");
                        boolean mh5tkUpdated = (newMh5tk != null && !newMh5tk.equals(oldMh5tk));

                        String updatedTime = java.time.LocalDateTime.now().format(
                                java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
                        cookieMapper.update(null,
                                new LambdaUpdateWrapper<XianyuCookie>()
                                        .eq(XianyuCookie::getId, cookie.getId())
                                        .set(XianyuCookie::getCookieText, newCookieStr)
                                        .set(XianyuCookie::getCookieStatus, 1)
                                        .set(XianyuCookie::getUpdatedTime, updatedTime)
                                        .set(mh5tkUpdated && newMh5tk != null, XianyuCookie::getMH5Tk, newMh5tk)
                        );

                        if (mh5tkUpdated) {
                            log.info("【账号{}】✅ _m_h5_tk已从hasLogin响应中更新", accountId);
                        }
                        log.info("【账号{}】✅ Cookie已通过SessionCookieJar自动更新到数据库", accountId);
                    } else {
                        if (cookie.getCookieStatus() == null || cookie.getCookieStatus() != 1) {
                            String updatedTime = java.time.LocalDateTime.now().format(
                                    java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
                            cookieMapper.update(null,
                                    new LambdaUpdateWrapper<XianyuCookie>()
                                            .eq(XianyuCookie::getXianyuAccountId, accountId)
                                            .set(XianyuCookie::getCookieStatus, 1)
                                            .set(XianyuCookie::getUpdatedTime, updatedTime)
                            );
                            log.info("【账号{}】✅ Cookie状态已更新为有效", accountId);
                        }
                        log.info("【账号{}】Cookie无变化，登录态仍然有效", accountId);
                    }

                    // 成功续期不写操作日志，避免前端被保活成功刷屏
                    return true;
                } else {
                    // 走到这里说明 content.success=false 且不是resultCode=100/失效的明确终态
                    //（那种终态已在 loginExpired 分支直接标cookie_status=2并return）。这种"信封异常/未知"
                    //情况才允许按原策略重试2次。
                    // 中间重试只打应用日志，最终失败由 refreshCookie 统一写操作日志
                    log.warn("【账号{}】⚠️ hasLogin响应success=false但非明确终态，准备重试... (重试次数: {}/2)", accountId, retryCount + 1);

                    Thread.sleep(500);
                    return doCheckLoginStatusWithRetry(accountId, retryCount + 1, logOperation);
                }
            }

        } catch (Exception e) {
            // 中间重试异常只打应用日志，最终失败由 refreshCookie 统一写操作日志
            log.error("【账号{}】检查登录状态异常，准备重试... (重试次数: {}/2)", accountId, retryCount + 1, e);

            try {
                Thread.sleep(500);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
            return doCheckLoginStatusWithRetry(accountId, retryCount + 1, logOperation);
        }
    }

    @Override
    public boolean refreshCookie(Long accountId) {
        synchronized (getRefreshLock(accountId)) {
            try {
                log.info("【账号{}】开始刷新Cookie...", accountId);

                // 已确认为失效终态(2=过期/3=风控)的Cookie直接跳过自动保活，
                // 避免每60-90分钟对死账号空转一次hasLogin请求（曾经导致连续上千次空转）。
                XianyuCookie existing = cookieMapper.selectOne(
                        new LambdaQueryWrapper<XianyuCookie>()
                                .eq(XianyuCookie::getXianyuAccountId, accountId)
                                .orderByDesc(XianyuCookie::getCreatedTime)
                                .last("LIMIT 1"));
                if (existing != null && existing.getCookieStatus() != null
                        && (existing.getCookieStatus() == 2 || existing.getCookieStatus() == 3)) {
                    log.debug("【账号{}】Cookie状态={}，跳过自动保活，等待用户重新扫码/更新Cookie",
                            accountId, existing.getCookieStatus());
                    return false;
                }

                // 通过hasLogin接口刷新Cookie
                boolean success = doCheckLoginStatus(accountId, true); // 主动刷新，记录日志
                if (!success) {
                    log.warn("【账号{}】hasLogin刷新失败，停止自动兜底并等待后续重试", accountId);
                    operationLogService.log(accountId,
                            OperationConstants.Type.REFRESH,
                            OperationConstants.Module.COOKIE,
                            "hasLogin刷新失败，将在下次检查时重试",
                            OperationConstants.Status.FAIL,
                            OperationConstants.TargetType.COOKIE,
                            String.valueOf(accountId),
                            null, null, null, null);
                }

                if (success) {
                    consecutiveRefreshFailures.remove(accountId);
                    // 成功续期只打应用日志；若账号从异常恢复，updateAccountStatusToNormal 会单独记一条状态变更
                    log.info("【账号{}】✅ Cookie刷新成功", accountId);
                    updateAccountStatusToNormal(accountId, "Cookie刷新成功，账号状态恢复正常");
                } else {
                    int failureCount = consecutiveRefreshFailures.merge(accountId, 1, Integer::sum);
                    log.warn("【账号{}】Cookie保活失败（连续{}/{}次），保持当前Cookie状态，等待业务接口确认是否失效",
                            accountId, failureCount, REFRESH_FAILURE_THRESHOLD);

                    // 记录操作日志
                    operationLogService.log(accountId,
                            OperationConstants.Type.REFRESH,
                            OperationConstants.Module.COOKIE,
                            failureCount >= REFRESH_FAILURE_THRESHOLD
                                    ? "Cookie连续保活失败，保持当前Cookie状态，等待业务接口确认是否失效"
                                    : "Cookie保活失败，将在下次检查时重试",
                            OperationConstants.Status.FAIL,
                            OperationConstants.TargetType.COOKIE,
                            String.valueOf(accountId),
                            null, null, "Cookie保活失败", null);
                }

                return success;

            } catch (Exception e) {
                log.error("【账号{}】刷新Cookie失败", accountId, e);
                int failureCount = consecutiveRefreshFailures.merge(accountId, 1, Integer::sum);

                // 记录操作日志
                operationLogService.log(accountId,
                        OperationConstants.Type.REFRESH,
                        OperationConstants.Module.COOKIE,
                        failureCount >= REFRESH_FAILURE_THRESHOLD
                                ? "Cookie连续保活异常，保持当前Cookie状态，等待业务接口确认是否失效: " + e.getMessage()
                                : "Cookie保活异常: " + e.getMessage(),
                        OperationConstants.Status.FAIL,
                        OperationConstants.TargetType.COOKIE,
                        String.valueOf(accountId),
                        null, null, e.getMessage(), null);

                return false;
            }
        }
    }

    /**
     * 通过真实业务API续活会话（对齐Python的refresh_token方法）
     *
     * 调用 mtop.taobao.idlemessage.pc.loginuser.get（IM模块的登录用户信息查询），
     * 服务端响应时通过 Set-Cookie 延长会话过期时间，这才是Python参考项目
     * (goofish_live.py user_alive -> xianyu.refresh_token)的真正保活方式。
     *
     * 与 hasLogin.do（被动状态检查）的差异：
     * - hasLogin 只会告诉你"当前是否还登录"，不会延长会话寿命
     * - loginuser.get 是真实业务调用，服务端会通过 Set-Cookie 续命 Cookie
     *
     * 设计要点（对齐Python goofish_apis.py refresh_token）：
     * 1. 从数据库读取最新Cookie，构建SessionCookieJar（模拟requests.Session）
     * 2. 用_m_h5_tk的前半段作为token生成MD5签名
     * 3. POST到 h5api.m.goofish.com/h5/mtop.taobao.idlemessage.pc.loginuser.get/1.0/
     *    data={}, OkHttp通过CookieJar自动携带Cookie并吸收响应Set-Cookie
     * 4. 解析响应ret字段判断成功/失败；session过期令牌异常时返回false由上层做hasLogin兜底
     * 5. 失败终态（ret含SESSION_EXPIRED/TOKEN_EXPIRED）→ 标cookie_status=2并通知，避免业务死循环
     * 6. 成功则将SessionCookieJar中合并后的新Cookie落库
     */
    @Override
    public boolean refreshTokenKeepAlive(Long accountId) {
        synchronized (getRefreshLock(accountId)) {
            // 与refreshCookie保持同样的入口约束：死账号直接跳过
            XianyuCookie existing = cookieMapper.selectOne(
                    new LambdaQueryWrapper<XianyuCookie>()
                            .eq(XianyuCookie::getXianyuAccountId, accountId)
                            .orderByDesc(XianyuCookie::getCreatedTime)
                            .last("LIMIT 1"));
            if (existing != null && existing.getCookieStatus() != null
                    && (existing.getCookieStatus() == 2 || existing.getCookieStatus() == 3)) {
                log.debug("【账号{}】Cookie状态={}，跳过业务API保活", accountId, existing.getCookieStatus());
                return false;
            }
            if (existing == null || existing.getCookieText() == null) {
                log.warn("【账号{}】未找到Cookie，无法执行refresh_token保活", accountId);
                return false;
            }

            String oldCookieStr = existing.getCookieText();
            String oldMh5tkRaw = XianyuSignUtils.parseCookies(oldCookieStr).get("_m_h5_tk");
            String token = (oldMh5tkRaw != null && oldMh5tkRaw.contains("_"))
                    ? oldMh5tkRaw.split("_")[0] : "";

            // data固定为空对象，与Python一致
            String dataVal = "{}";
            String timestamp = String.valueOf(System.currentTimeMillis());
            String sign = XianyuSignUtils.generateSign(timestamp, token, dataVal);

            String url = REFRESH_TOKEN_URL
                    + "?jsv=2.7.2&appKey=34839810&t=" + urlEncode(timestamp)
                    + "&sign=" + urlEncode(sign)
                    + "&v=1.0&type=originaljson&accountSite=xianyu"
                    + "&dataType=json&timeout=20000"
                    + "&api=mtop.taobao.idlemessage.pc.loginuser.get"
                    + "&sessionOption=AutoLoginOnly&spm_cnt=a21ybx.im.0.0"
                    + "&spm_pre=a21ybx.item.want.1.12523da6waCtUp"
                    + "&log_id=12523da6waCtUp";

            RequestBody body = RequestBody.create(
                    "data=" + urlEncode(dataVal),
                    MediaType.parse("application/x-www-form-urlencoded"));

            Request request = new Request.Builder()
                    .url(url)
                    .post(body)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/146.0.0.0 Safari/537.36")
                    .header("Accept", "application/json")
                    .header("Accept-Language", "en,zh-CN;q=0.9,zh;q=0.8,zh-TW;q=0.7,ja;q=0.6")
                    .header("Origin", "https://www.goofish.com")
                    .header("Referer", "https://www.goofish.com/")
                    .header("sec-ch-ua", "\"Chromium\";v=\"146\", \"Not-A.Brand\";v=\"24\", \"Google Chrome\";v=\"146\"")
                    .header("sec-ch-ua-mobile", "?0")
                    .header("sec-ch-ua-platform", "\"Windows\"")
                    .header("sec-fetch-dest", "empty")
                    .header("sec-fetch-mode", "cors")
                    .header("sec-fetch-site", "same-site")
                    .header("priority", "u=1, i")
                    .build();

            SessionCookieJar cookieJar = new SessionCookieJar(oldCookieStr);
            OkHttpClient client = cookieJar.createHttpClient();

            try (Response response = client.newCall(request).execute()) {
                if (!response.isSuccessful()) {
                    log.warn("【账号{}】refresh_token保活HTTP失败: {}", accountId, response.code());
                    return false;
                }
                String responseBody = response.body() != null ? response.body().string() : "";
                log.debug("【账号{}】refresh_token响应: {}", accountId, responseBody);

                @SuppressWarnings("unchecked")
                Map<String, Object> responseMap = objectMapper.readValue(responseBody, Map.class);
                @SuppressWarnings("unchecked")
                List<String> ret = (List<String>) responseMap.get("ret");
                if (ret == null || ret.isEmpty()) {
                    log.warn("【账号{}】refresh_token响应缺少ret字段", accountId);
                    return false;
                }
                String retCode = ret.get(0);

                // 令牌/session过期——属可以由hasLogin兜底恢复的暂时性失效，返回false上层会回退到hasLogin
                if (retCode.contains("FAIL_SYS_TOKEN_EXOIRED")
                        || retCode.contains("FAIL_SYS_TOKEN_EXPIRED")
                        || retCode.contains("FAIL_SYS_SESSION_EXPIRED")
                        || retCode.contains("令牌过期")) {
                    log.warn("【账号{}】refresh_token提示令牌过期: {}，将回退hasLogin兜底", accountId, retCode);
                    return false;
                }

                // 风控
                if (retCode.contains("RGV587_ERROR") || retCode.contains("被挤爆啦")
                        || retCode.contains("FAIL_SYS_USER_VALIDATE")) {
                    log.error("【账号{}】refresh_token触发风控: {}", accountId, retCode);
                    handleCaptchaRiskControl(accountId);
                    return false;
                }

                if (!retCode.contains("SUCCESS")) {
                    log.warn("【账号{}】refresh_token未成功: {}", accountId, retCode);
                    return false;
                }

                // 成功：把SessionCookieJar里合并Set-Cookie后的新Cookie落库
                String newCookieStr = cookieJar.getCookieString();
                boolean cookieChanged = !newCookieStr.equals(oldCookieStr);
                String updatedTime = java.time.LocalDateTime.now().format(
                        java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
                Map<String, String> newCookies = XianyuSignUtils.parseCookies(newCookieStr);
                String newMh5tk = newCookies.get("_m_h5_tk");
                boolean mh5tkUpdated = newMh5tk != null && !newMh5tk.equals(oldMh5tkRaw);

                cookieMapper.update(null,
                        new LambdaUpdateWrapper<XianyuCookie>()
                                .eq(XianyuCookie::getId, existing.getId())
                                .set(XianyuCookie::getCookieText, newCookieStr)
                                .set(XianyuCookie::getCookieStatus, 1)
                                .set(XianyuCookie::getUpdatedTime, updatedTime)
                                .set(mh5tkUpdated && newMh5tk != null, XianyuCookie::getMH5Tk, newMh5tk));

                // 保活成功认定为有效，失败计数清零；若账号被标成异常(-2)也顺手恢复
                consecutiveRefreshFailures.remove(accountId);
                updateAccountStatusToNormal(accountId, "refresh_token保活成功");

                log.info("【账号{}】✅ refresh_token保活成功 (cookieChanged={}, mh5tkUpdated={})",
                        accountId, cookieChanged, mh5tkUpdated);
                if (!cookieChanged && !mh5tkUpdated) {
                    log.info("【账号{}】refresh_token仅完成存活检测，服务端未下发新Cookie", accountId);
                    return false;
                }
                return true;

            } catch (Exception e) {
                log.error("【账号{}】refresh_token保活异常", accountId, e);
                return false;
            }
        }
    }

    /**
     * URL编码辅助
     */
    private String urlEncode(String s) {
        try {
            return URLEncoder.encode(s, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return s;
        }
    }

    /**
     * 风控处理：标cookie_status=3 + 发通知
     */
    private void handleCaptchaRiskControl(Long accountId) {
        try {
            // 行级更新：先定位当前最新行，避免按accountId裸写影响其它历史行
            XianyuCookie row = cookieMapper.selectOne(
                    new LambdaQueryWrapper<XianyuCookie>()
                            .eq(XianyuCookie::getXianyuAccountId, accountId)
                            .orderByDesc(XianyuCookie::getCreatedTime)
                            .last("LIMIT 1"));
            if (row != null) {
                cookieMapper.update(null,
                        new LambdaUpdateWrapper<XianyuCookie>()
                                .eq(XianyuCookie::getId, row.getId())
                                .set(XianyuCookie::getCookieStatus, 3));
            }
            operationLogService.log(accountId,
                    OperationConstants.Type.VERIFY,
                    OperationConstants.Module.COOKIE,
                    "refresh_token触发风控验证，需要人工处理滑块",
                    OperationConstants.Status.FAIL,
                    OperationConstants.TargetType.COOKIE,
                    String.valueOf(accountId),
                    null, null, "触发风控", null);
            if (notificationService != null) {
                XianyuAccount account = accountMapper.selectById(accountId);
                String accountNote = account != null && account.getAccountNote() != null
                        && !account.getAccountNote().isEmpty()
                        ? account.getAccountNote() : accountId.toString();
                notificationService.emitEvent("captcha", "触发风控验证",
                        "账号 " + accountNote + " refresh_token保活时触发风控验证",
                        "accountId:" + accountId);
            }
        } catch (Exception ex) {
            log.error("【账号{}】风控处理失败", accountId, ex);
        }
    }

    private void updateAccountStatusToNormal(Long accountId, String reason) {
        try {
            XianyuAccount account = accountMapper.selectById(accountId);
            if (account != null && Objects.equals(account.getStatus(), -2)) {
                account.setStatus(1);
                accountMapper.updateById(account);
                log.info("【账号{}】Cookie刷新成功后，账号状态已恢复为1（正常）", accountId);
                operationLogService.log(accountId,
                        OperationConstants.Type.UPDATE,
                        OperationConstants.Module.ACCOUNT,
                        "Cookie刷新成功，账号状态已恢复正常",
                        OperationConstants.Status.SUCCESS,
                        OperationConstants.TargetType.ACCOUNT,
                        String.valueOf(accountId),
                        null, null, reason, null);
            }
        } catch (Exception e) {
            log.error("【账号{}】Cookie刷新成功后恢复账号状态失败", accountId, e);
            operationLogService.log(accountId,
                    OperationConstants.Type.UPDATE,
                    OperationConstants.Module.ACCOUNT,
                    "Cookie刷新成功后恢复账号状态失败",
                    OperationConstants.Status.FAIL,
                    OperationConstants.TargetType.ACCOUNT,
                    String.valueOf(accountId),
                    null, null, e.getMessage(), null);
        }
    }

    @Override
    public String clearDuplicateCookies(String cookieStr) {
        if (cookieStr == null || cookieStr.isEmpty()) {
            return cookieStr;
        }

        Map<String, String> cookies = new LinkedHashMap<>();
        String[] parts = cookieStr.split(";\\s*");

        for (int i = parts.length - 1; i >= 0; i--) {
            String part = parts[i];
            int idx = part.indexOf('=');
            if (idx > 0) {
                String key = part.substring(0, idx);
                String value = part.substring(idx + 1);
                cookies.putIfAbsent(key, value);
            }
        }

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : cookies.entrySet()) {
            if (sb.length() > 0) {
                sb.append("; ");
            }
            sb.append(entry.getKey()).append("=").append(entry.getValue());
        }

        return sb.toString();
    }

    /**
     * 通过账号级常驻浏览器会话保活Cookie（带冷却窗口）。
     *
     * 冷却窗口（browserRefreshCooldownMillis）内已有成功记录时直接返回true，
     * 不重复驱动浏览器访问页面，避免高频访问被平台风控。
     *
     * @param accountId 账号ID
     * @return true=保活成功（或冷却窗口内复用最近的成功结果）
     */
    Boolean refreshCookieWithBrowser(Long accountId) {
        Long last = lastBrowserRefreshTime.get(accountId);
        if (last != null && System.currentTimeMillis() - last < browserRefreshCooldownMillis) {
            log.debug("【账号{}】浏览器保活命中冷却窗口，复用最近成功结果", accountId);
            return Boolean.TRUE;
        }
        boolean ok = doBrowserKeepAlive(accountId);
        if (ok) {
            lastBrowserRefreshTime.put(accountId, System.currentTimeMillis());
        }
        return ok;
    }

    /**
     * 实际执行浏览器保活链路：委托给账号级常驻浏览器会话（Playwright页面访问+Cookie同步）
     */
    private boolean doBrowserKeepAlive(Long accountId) {
        if (browserCookieKeepAliveService == null) {
            log.debug("【账号{}】浏览器保活服务不可用", accountId);
            return false;
        }
        try {
            return browserCookieKeepAliveService.keepAlive(accountId);
        } catch (Exception e) {
            log.warn("【账号{}】浏览器保活异常: {}", accountId, e.getMessage());
            return false;
        }
    }

}
