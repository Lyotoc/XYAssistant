package com.feijimiao.xianyuassistant.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.feijimiao.xianyuassistant.config.PlaywrightManager;
import com.feijimiao.xianyuassistant.config.WebSocketConfig;
import com.feijimiao.xianyuassistant.entity.XianyuAccount;
import com.feijimiao.xianyuassistant.entity.XianyuCookie;
import com.feijimiao.xianyuassistant.mapper.XianyuAccountMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuCookieMapper;
import com.feijimiao.xianyuassistant.service.CookieRefreshService;
import com.feijimiao.xianyuassistant.service.BrowserCookieKeepAliveService;
import com.feijimiao.xianyuassistant.service.OperationLogService;
import com.feijimiao.xianyuassistant.service.TokenRefreshService;
import com.feijimiao.xianyuassistant.service.WebSocketTokenService;
import com.feijimiao.xianyuassistant.utils.SessionCookieJar;
import com.feijimiao.xianyuassistant.utils.XianyuSignUtils;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import com.feijimiao.xianyuassistant.exception.CaptchaRequiredException;
import com.feijimiao.xianyuassistant.exception.CookieExpiredException;
import com.feijimiao.xianyuassistant.service.WebSocketService;

import static com.feijimiao.xianyuassistant.constants.OperationConstants.Module.COOKIE;
import static com.feijimiao.xianyuassistant.constants.OperationConstants.Module.TOKEN;
import static com.feijimiao.xianyuassistant.constants.OperationConstants.Status.FAIL;
import static com.feijimiao.xianyuassistant.constants.OperationConstants.Status.SUCCESS;
import static com.feijimiao.xianyuassistant.constants.OperationConstants.Type.REFRESH;
import static com.feijimiao.xianyuassistant.constants.OperationConstants.Type.UPDATE;

/**
 * Token刷新服务实现
 *
 * <p>功能：</p>
 * <ul>
 *   <li>按需刷新_m_h5_tk token</li>
 *   <li>低频检查未连接账号的Cookie恢复状态</li>
 *   <li>定期刷新websocket_token（每分钟检查，1小时刷新）</li>
 *   <li>监控token过期时间</li>
 *   <li>自动重新获取过期的token</li>
 * </ul>
 *
 * <p>优化策略（参考Python实现）：</p>
 * <ul>
 *   <li>Python采用"按需刷新"策略：只在token获取失败时才调用hasLogin</li>
 *   <li>已连接账号以WebSocket心跳为准，不额外调用passport hasLogin</li>
 *   <li>未连接账号使用60-90分钟随机兜底间隔</li>
 *   <li>主要依赖token刷新失败时的自动重试机制来触发hasLogin</li>
 *   <li>WebSocket token保持每分钟检查，1小时刷新的策略</li>
 * </ul>
 */
@Slf4j
@Service
public class TokenRefreshServiceImpl implements TokenRefreshService {

    private static final long ONE_MINUTE_MS = 60 * 1000L;

    @Autowired
    private XianyuAccountMapper accountMapper;

    @Autowired
    private XianyuCookieMapper cookieMapper;

    @Autowired
    private WebSocketTokenService webSocketTokenService;

    @Autowired
    private OperationLogService operationLogService;

    @Autowired
    private CookieRefreshService cookieRefreshService;

    @Autowired(required = false)
    private BrowserCookieKeepAliveService browserCookieKeepAliveService;

    @Autowired
    private WebSocketConfig webSocketConfig;

    @Autowired
    private PlaywrightManager playwrightManager;

    private volatile long nextCookieKeepAliveTime = 0;

    // WebSocket 心跳只维持长连接，不能替代 HTTP Cookie 续期。
    // 因此无论是否已连接，正常账号都必须进入本保活任务。
    @Autowired(required = false)
    @Lazy
    private WebSocketService webSocketService;

    @PostConstruct
    public void initRefreshSchedules() {
        scheduleNextCookieKeepAlive();
    }

    private long randomRefreshDelayMinutes() {
        int minMinutes = Math.max(1, webSocketConfig.getCredentialRefreshMinMinutes());
        int maxMinutes = Math.max(minMinutes, webSocketConfig.getCredentialRefreshMaxMinutes());
        return ThreadLocalRandom.current().nextLong(minMinutes, maxMinutes + 1L);
    }

    private void scheduleNextCookieKeepAlive() {
        long delayMinutes = randomRefreshDelayMinutes();
        nextCookieKeepAliveTime = System.currentTimeMillis() + delayMinutes * ONE_MINUTE_MS;
        log.info("📅 下次Cookie保活检查将在 {} 分钟后执行", delayMinutes);
    }
    
    /**
     * 闲鱼API地址（用于刷新_m_h5_tk）
     */
    private static final String API_H5_TK = "https://h5api.m.goofish.com/h5/mtop.gaia.nodejs.gaia.idle.data.gw.v2.index.get/1.0/";
    
    /**
     * 刷新_m_h5_tk token
     * 通过调用闲鱼API，服务器会返回新的_m_h5_tk
     * 
     * 参考Python逻辑：
     * 1. 调用H5 API获取新的_m_h5_tk
     * 2. 如果失败，重试最多2次
     * 3. 重试失败后，调用hasLogin刷新Cookie
     * 4. hasLogin成功后，重新尝试获取_m_h5_tk
     */
    @Override
    public boolean refreshMh5tkToken(Long accountId) {
        return refreshMh5tkTokenWithRetry(accountId, 0, false);
    }
    
    /**
     * 刷新_m_h5_tk token（带重试机制）
     * 参考Python XianyuApis.get_token的重试逻辑
     * 
     * @param accountId 账号ID
     * @param retryCount 当前重试次数
     * @param hasLoginAttempted 是否已经尝试过hasLogin刷新
     * @return 是否成功
     */
    private boolean refreshMh5tkTokenWithRetry(Long accountId, int retryCount, boolean hasLoginAttempted) {
        try {
            log.info("【账号{}】开始刷新_m_h5_tk token... (重试次数: {})", accountId, retryCount);

            XianyuCookie cookie = cookieMapper.selectOne(
                    new LambdaQueryWrapper<XianyuCookie>()
                            .eq(XianyuCookie::getXianyuAccountId, accountId)
            );
            if (cookie == null || cookie.getCookieText() == null) {
                log.warn("【账号{}】未找到Cookie，无法刷新token", accountId);
                return false;
            }

            String oldCookieStr = cookie.getCookieText();
            SessionCookieJar cookieJar = new SessionCookieJar(oldCookieStr);

            Request request = new Request.Builder()
                    .url(API_H5_TK)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .header("Referer", "https://market.m.goofish.com/")
                    .get()
                    .build();

            OkHttpClient okHttpClient = cookieJar.createHttpClient();

            try (Response response = okHttpClient.newCall(request).execute()) {
                String newCookieStr = cookieJar.getCookieString();
                Map<String, String> newCookies = XianyuSignUtils.parseCookies(newCookieStr);
                String newMh5tk = newCookies.get("_m_h5_tk");

                if (newMh5tk != null && !newMh5tk.isEmpty()) {
                    Map<String, String> oldCookies = XianyuSignUtils.parseCookies(oldCookieStr);
                    String oldMh5tk = oldCookies.get("_m_h5_tk");
                    boolean mh5tkChanged = !newMh5tk.equals(oldMh5tk);

                    if (mh5tkChanged) {
                        cookie.setCookieText(newCookieStr);
                        cookie.setMH5Tk(newMh5tk);
                        cookieMapper.updateById(cookie);

                        // 成功续期只打应用日志，不写操作日志，避免前端被保活成功刷屏
                        log.info("【账号{}】✅ _m_h5_tk token刷新成功", accountId);
                        return true;
                    } else {
                        log.info("【账号{}】_m_h5_tk未变化，Token仍然有效", accountId);
                        return true;
                    }
                }

                log.warn("【账号{}】⚠️ 响应中未包含新的_m_h5_tk", accountId);
                return handleMh5tkRefreshFailure(accountId, retryCount, hasLoginAttempted, "响应中未包含新Token");
            }

        } catch (Exception e) {
            log.error("【账号{}】刷新_m_h5_tk token失败", accountId, e);
            return handleMh5tkRefreshFailure(accountId, retryCount, hasLoginAttempted, "异常: " + e.getMessage());
        }
    }
    
    /**
     * 处理_m_h5_tk刷新失败的情况
     * 参考Python XianyuApis.get_token的失败处理逻辑
     * 
     * @param accountId 账号ID
     * @param retryCount 当前重试次数
     * @param hasLoginAttempted 是否已经尝试过hasLogin刷新
     * @param reason 失败原因
     * @return 是否成功
     */
    private boolean handleMh5tkRefreshFailure(Long accountId, int retryCount, boolean hasLoginAttempted, String reason) {
        // 参考Python: retry_count < 2 时直接重试
        if (retryCount < 2) {
            log.warn("【账号{}】_m_h5_tk刷新失败({})，准备重试... (重试次数: {}/2)",
                    accountId, reason, retryCount + 1);

            try {
                // 随机间隔500-1500ms，避免固定间隔被识别为机器人
                long randomInterval = 500 + new java.util.Random().nextLong(1001);
                Thread.sleep(randomInterval);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            return refreshMh5tkTokenWithRetry(accountId, retryCount + 1, hasLoginAttempted);
        }
        
        // 如果已经尝试过hasLogin，不再重试，直接返回失败
        if (hasLoginAttempted) {
            log.error("【账号{}】已尝试过hasLogin刷新但仍无法获取_m_h5_tk，保留Cookie状态由Cookie保活独立判定", accountId);
            
            // 记录操作日志
            operationLogService.log(accountId,
                REFRESH,
                TOKEN,
                "_m_h5_tk Token刷新失败：hasLogin后仍无法获取",
                FAIL,
                TOKEN,
                String.valueOf(accountId),
                null, null, "hasLogin后仍无法获取Token", null);
            
            return false;
        }
        
        // 参考Python: retry_count >= 2 时，调用hasLogin刷新Cookie后重试
        log.warn("【账号{}】_m_h5_tk刷新重试已达上限，尝试通过hasLogin刷新Cookie...", accountId);
        return refreshMh5tkViaHasLogin(accountId, 0);
    }
    
    /**
     * 通过hasLogin刷新Cookie后重新获取_m_h5_tk
     * 参考Python: get_token中retry_count >= 2时的逻辑
     * 
     * @param accountId 账号ID
     * @param hasLoginRetryCount hasLogin重试次数
     * @return 是否成功
     */
    private boolean refreshMh5tkViaHasLogin(Long accountId, int hasLoginRetryCount) {
        if (hasLoginRetryCount >= 2) {
            log.error("【账号{}】hasLogin刷新重试次数已达上限，_m_h5_tk刷新失败，保留Cookie状态由Cookie保活独立判定", accountId);
            
            // 记录操作日志
            operationLogService.log(accountId,
                REFRESH,
                TOKEN,
                "_m_h5_tk Token刷新失败：hasLogin保活后仍无法获取Token",
                FAIL,
                TOKEN,
                String.valueOf(accountId),
                null, null, "hasLogin保活后仍无法获取Token", null);
            
            return false;
        }
        
        log.info("【账号{}】开始通过hasLogin刷新Cookie... (重试次数: {}/2)", 
                accountId, hasLoginRetryCount);
        
        try {
            // 调用CookieRefreshService的checkLoginStatus方法（即hasLogin）
            boolean refreshSuccess = cookieRefreshService.checkLoginStatus(accountId);
            
            if (refreshSuccess) {
                log.info("【账号{}】hasLogin成功，登录态有效，准备重新获取_m_h5_tk（重置重试计数）", accountId);

                try {
                    // 随机间隔500-1500ms，避免固定间隔被识别为机器人
                    long randomInterval = 500 + new java.util.Random().nextLong(1001);
                    Thread.sleep(randomInterval);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }

                // 重置retryCount为0，重新开始获取_m_h5_tk流程
                // 标记hasLoginAttempted=true，防止无限循环
                return refreshMh5tkTokenWithRetry(accountId, 0, true);
            } else {
                log.warn("【账号{}】hasLogin失败", accountId);
            }
        } catch (CaptchaRequiredException e) {
            log.warn("【账号{}】hasLogin后继续刷新Token时触发滑块验证，停止自动重试，等待人工处理", accountId);
            throw e;
        } catch (CookieExpiredException e) {
            throw e;
        } catch (Exception e) {
            log.error("【账号{}】hasLogin刷新过程发生异常", accountId, e);
        }
        
        // hasLogin失败，重试
        return refreshMh5tkViaHasLogin(accountId, hasLoginRetryCount + 1);
    }
    
    /**
     * 刷新WebSocket token
     */
    @Override
    public boolean refreshWebSocketToken(Long accountId) {
        try {
            log.info("【账号{}】开始刷新WebSocket token...", accountId);
            
            // 调用WebSocketTokenService重新获取token
            String newToken = webSocketTokenService.refreshToken(accountId);
            
            if (newToken != null && !newToken.isEmpty()) {
                log.info("【账号{}】✅ WebSocket token刷新成功", accountId);
                return true;
            } else {
                log.warn("【账号{}】⚠️ WebSocket token刷新失败", accountId);
                return false;
            }
            
        } catch (Exception e) {
            log.error("【账号{}】刷新WebSocket token失败", accountId, e);
            return false;
        }
    }
    
    /**
     * 检查token是否需要刷新
     */
    @Override
    public boolean needsRefresh(Long accountId) {
        try {
            if (webSocketService == null || !webSocketService.isConnected(accountId)) {
                log.debug("【账号{}】WebSocket未连接，跳过WebSocket token保活检查", accountId);
                return false;
            }

            XianyuCookie cookie = cookieMapper.selectOne(
                    new LambdaQueryWrapper<XianyuCookie>()
                            .eq(XianyuCookie::getXianyuAccountId, accountId)
            );
            if (cookie == null) {
                return false;
            }
            
            // Cookie 已过期/失效时不再主动刷新 token，避免对死账号空转请求
            Integer cookieStatus = cookie.getCookieStatus();
            if (cookieStatus != null && (cookieStatus == 2 || cookieStatus == 3)) {
                return false;
            }

            // 检查WebSocket token是否即将过期（提前1小时刷新）
            if (cookie.getTokenExpireTime() != null) {
                long currentTime = System.currentTimeMillis();
                long expireTime = cookie.getTokenExpireTime();
                if (expireTime <= 0) {
                    log.debug("【账号{}】WebSocket token未初始化，跳过后台保活刷新", accountId);
                    return false;
                }
                long oneHour = 60 * 60 * 1000;
                
                if (expireTime - currentTime < oneHour) {
                    log.info("【账号{}】WebSocket token即将过期，需要刷新", accountId);
                    return true;
                }
            }
            
            // _m_h5_tk没有明确的过期时间，建议每2小时刷新一次
            // 这里可以通过记录上次刷新时间来判断
            
            return false;
            
        } catch (Exception e) {
            log.error("【账号{}】检查token状态失败", accountId, e);
            return false;
        }
    }
    
    /**
     * 定时任务：Cookie保活 + _m_h5_tk Token刷新（合并任务）
     *
     * 设计演进（对齐Python goofish_live.py user_alive -> refresh_token）：
     * - Python 主保活 = 每10分钟调一次 mtop.taobao.idlemessage.pc.loginuser.get（真实业务API）
     *   requests.Session 自动合并响应 Set-Cookie 来续命会话
     * - 之前主保活用 hasLogin.do（passport会话状态被动检查），不会延长会话寿命，
     *   导致Cookie比Python更容易过期（间隔还从10min被拉到60-90min）
     *
     * 当前策略：
     * 1. 主保活：每账号常驻浏览器上下文访问闲鱼页面并同步Cookie（已连接账号也执行）
     * 2. 浏览器不可用时回退 refreshTokenKeepAlive（mtop.loginuser.get）
     * 3. MTOP未续期时再以 hasLogin 检查登录状态
     * 4. 同一轮刷新 _m_h5_tk；死账号(cookie_status∈{2,3})直接跳过
     * 5. 间隔由 websocket.credentialRefreshMinMinutes/MaxMinutes 控制
     * 6. 多账号间随机5-15秒抖动，避免请求集中
     */
    @Scheduled(fixedDelay = ONE_MINUTE_MS, initialDelay = ONE_MINUTE_MS)
    public void scheduledCookieKeepAlive() {
        if (System.currentTimeMillis() < nextCookieKeepAliveTime) {
            return;
        }
        scheduleNextCookieKeepAlive();
        try {
            log.info("🔄 开始定期Cookie保活 + Token刷新检查...");

            List<XianyuAccount> accounts = accountMapper.selectList(null);
            int keepAliveSuccessCount = 0;
            int tokenRefreshSuccessCount = 0;
            int failCount = 0;

            for (int accountIndex = 0; accountIndex < accounts.size(); accountIndex++) {
                XianyuAccount account = accounts.get(accountIndex);
                if (account.getStatus() == 1) {
                    try {
                        // 主保活：使用账号级常驻浏览器会话，模拟真实页面访问并同步最新Cookie。
                        boolean refreshOk = browserCookieKeepAliveService != null
                                && browserCookieKeepAliveService.keepAlive(account.getId());

                        // 浏览器不可用时，回退业务API续命（对齐Python refresh_token）。
                        if (!refreshOk) {
                            log.info("【账号{}】浏览器保活未成功，回退refresh_token", account.getId());
                            refreshOk = cookieRefreshService.refreshTokenKeepAlive(account.getId());
                        }

                        // 业务API保活失败但不是死账号时，回退到 hasLogin 兜底（可能续命成功）
                        if (!refreshOk) {
                            log.info("【账号{}】refresh_token保活未成功，回退hasLogin兜底", account.getId());
                            refreshOk = cookieRefreshService.refreshCookie(account.getId());
                        }

                        if (refreshOk) {
                            keepAliveSuccessCount++;
                            // 常态保活成功不写操作日志
                            log.debug("【账号{}】Cookie恢复成功", account.getId());

                            boolean tokenOk = refreshMh5tkToken(account.getId());
                            if (tokenOk) {
                                tokenRefreshSuccessCount++;
                                log.info("【账号{}】✅ Cookie保活 + Token刷新成功", account.getId());
                            } else {
                                log.warn("【账号{}】⚠️ Cookie保活成功但Token刷新失败", account.getId());
                            }
                        } else {
                            failCount++;
                            log.warn("【账号{}】Cookie保活失败，保持当前Cookie状态，等待业务接口确认是否失效", account.getId());
                        }
                    } catch (Exception e) {
                        failCount++;
                        log.warn("【账号{}】Cookie保活异常: {}", account.getId(), e.getMessage());
                    }

                    // 随机间隔5-15秒，避免频繁请求和被识别为机器人
                    if (accountIndex < accounts.size() - 1) {
                        int randomInterval = 5000 + new java.util.Random().nextInt(10001);
                        Thread.sleep(randomInterval);
                    }
                }
            }

            log.info("✅ Cookie保活 + Token刷新完成: 保活成功{}个, Token刷新成功{}个, 失败{}个",
                    keepAliveSuccessCount, tokenRefreshSuccessCount, failCount);

        } catch (Exception e) {
            log.error("定期Cookie保活检查失败", e);
        }
    }

    /**
     * 定时任务：检查并刷新WebSocket token
     * 与Python完全一致：每分钟检查一次，1小时刷新一次
     *
     * 优化策略：
     * 1. 保持每分钟检查一次（与Python一致）
     * 2. 添加随机间隔（3-8秒），避免多账号同时请求
     */
    @Scheduled(fixedDelay = 60 * 1000, initialDelay = 60 * 1000)
    public void scheduledRefreshWebSocketToken() {
        try {
            // 与Python完全一致：每分钟检查一次，判断是否需要刷新（1小时）
            log.debug("🔄 检查WebSocket token是否需要刷新...");

            List<XianyuAccount> accounts = accountMapper.selectList(null);

            for (XianyuAccount account : accounts) {
                if (account.getStatus() == 1) { // 只刷新正常状态的账号
                    // WebSocket token 保活只服务于当前已连接账号；未连接账号不主动刷新，
                    // 避免 WebSocket token 状态反向干扰 Cookie 保活状态。
                    if (webSocketService == null || !webSocketService.isConnected(account.getId())) {
                        continue;
                    }
                    // 检查是否需要刷新（提前1小时刷新，与Python一致）
                    if (needsRefresh(account.getId())) {
                        log.info("🔄 账号{}的WebSocket token即将过期，开始刷新...", account.getId());
                        boolean success = refreshWebSocketToken(account.getId());

                        if (success) {
                            log.info("✅ 账号{}的WebSocket token刷新成功", account.getId());
                        } else {
                            log.warn("⚠️ 账号{}的WebSocket token刷新失败，将在下次检查时重试", account.getId());
                        }

                        // 随机间隔3-8秒，避免频繁请求
                        int randomInterval = 3000 + new java.util.Random().nextInt(5001);
                        Thread.sleep(randomInterval);
                    }
                }
            }

        } catch (Exception e) {
            log.error("定时检查WebSocket token失败", e);
        }
    }
    
    /**
     * 刷新所有账号的token
     *
     * 优化策略：
     * 1. 添加随机间隔（5-10秒），避免多账号同时请求被识别为机器人
     */
    @Override
    public void refreshAllAccountsTokens() {
        try {
            List<XianyuAccount> accounts = accountMapper.selectList(null);

            int successCount = 0;
            int failCount = 0;

            for (XianyuAccount account : accounts) {
                if (account.getStatus() == 1) { // 只刷新正常状态的账号
                    boolean success = refreshMh5tkToken(account.getId());
                    if (success) {
                        successCount++;
                    } else {
                        failCount++;
                    }

                    // 随机间隔5-10秒，避免频繁请求被检测
                    int randomInterval = 5000 + new java.util.Random().nextInt(5001);
                    Thread.sleep(randomInterval);
                }
            }

            log.info("✅ _m_h5_tk token刷新完成: 成功{}个, 失败{}个", successCount, failCount);

        } catch (Exception e) {
            log.error("刷新所有账号token失败", e);
        }
    }

    @Scheduled(fixedDelay = 60 * ONE_MINUTE_MS, initialDelay = 5 * ONE_MINUTE_MS)
    public void scheduledCleanPlaywrightTempFiles() {
        try {
            playwrightManager.cleanTempFiles();
        } catch (Exception e) {
            log.warn("清理Playwright临时文件异常: {}", e.getMessage());
        }
    }
}
