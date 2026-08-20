package com.feijimiao.xianyuassistant.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.feijimiao.xianyuassistant.config.PlaywrightManager;
import com.feijimiao.xianyuassistant.entity.XianyuCookie;
import com.feijimiao.xianyuassistant.mapper.XianyuCookieMapper;
import com.feijimiao.xianyuassistant.service.BrowserCookieKeepAliveService;
import com.feijimiao.xianyuassistant.utils.XianyuSignUtils;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.Cookie;
import com.microsoft.playwright.options.LoadState;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Keeps one long-lived Playwright context per account. All Playwright access is
 * serialized onto one dedicated thread because Playwright Java objects are not
 * thread safe. Database cookies seed the context; browser cookies are merged
 * back after each lightweight page visit.
 */
@Slf4j
@Service
public class BrowserCookieKeepAliveServiceImpl implements BrowserCookieKeepAliveService {

    private static final String HOME_URL = "https://www.goofish.com/";
    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    private final PlaywrightManager playwrightManager;
    private final XianyuCookieMapper cookieMapper;
    private final ExecutorService browserThread = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "xianyu-cookie-browser");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<Long, BrowserSession> sessions = new ConcurrentHashMap<>();

    @Value("${cookie-keep-alive.browser-enabled:true}")
    private boolean browserEnabled;

    public BrowserCookieKeepAliveServiceImpl(PlaywrightManager playwrightManager,
                                             XianyuCookieMapper cookieMapper) {
        this.playwrightManager = playwrightManager;
        this.cookieMapper = cookieMapper;
    }

    @Override
    public boolean keepAlive(Long accountId) {
        if (!browserEnabled) {
            return false;
        }
        try {
            Future<Boolean> future = browserThread.submit(() -> doKeepAlive(accountId));
            return future.get(45, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("【账号{}】浏览器保活失败: {}", accountId, e.getMessage());
            closeSession(accountId);
            return false;
        }
    }

    private boolean doKeepAlive(Long accountId) {
        XianyuCookie record = latestCookie(accountId);
        if (record == null || record.getCookieText() == null || record.getCookieText().isBlank()) {
            log.warn("【账号{}】没有可用于浏览器保活的Cookie", accountId);
            return false;
        }
        if (record.getCookieStatus() != null
                && (record.getCookieStatus() == 2 || record.getCookieStatus() == 3)) {
            return false;
        }

        BrowserSession session = sessions.get(accountId);
        if (session == null) {
            session = createSession(record.getCookieText());
            sessions.put(accountId, session);
        } else if (!record.getCookieText().equals(session.lastCookieText)) {
            // A QR login/manual update or another API may have produced newer cookies.
            seedCookies(session.context, record.getCookieText());
            session.lastCookieText = record.getCookieText();
        }

        try {
            session.page.navigate(HOME_URL, new Page.NavigateOptions().setTimeout(30000));
            session.page.waitForLoadState(LoadState.DOMCONTENTLOADED);

            String mergedCookie = mergeBrowserCookies(record.getCookieText(), session.context.cookies());
            if (mergedCookie.isBlank()) {
                return false;
            }
            Map<String, String> values = XianyuSignUtils.parseCookies(mergedCookie);
            String mh5tk = values.get("_m_h5_tk");
            boolean changed = !mergedCookie.equals(record.getCookieText());

            cookieMapper.update(null, new LambdaUpdateWrapper<XianyuCookie>()
                    .eq(XianyuCookie::getXianyuAccountId, accountId)
                    .set(XianyuCookie::getCookieText, mergedCookie)
                    .set(XianyuCookie::getCookieStatus, 1)
                    .set(XianyuCookie::getUpdatedTime, LocalDateTime.now().format(TIME_FORMATTER))
                    .set(mh5tk != null, XianyuCookie::getMH5Tk, mh5tk));
            session.lastCookieText = mergedCookie;
            log.info("【账号{}】✅ 浏览器保活完成 (cookieChanged={})", accountId, changed);
            return true;
        } catch (Exception e) {
            sessions.remove(accountId);
            closeQuietly(session);
            throw e;
        }
    }

    private BrowserSession createSession(String cookieText) {
        BrowserContext context = playwrightManager.createContext();
        seedCookies(context, cookieText);
        Page page = context.newPage();
        return new BrowserSession(context, page, cookieText);
    }

    private void seedCookies(BrowserContext context, String cookieText) {
        List<Cookie> cookies = new ArrayList<>();
        XianyuSignUtils.parseCookies(cookieText).forEach((name, value) -> {
            if (name != null && !name.isBlank() && value != null) {
                cookies.add(new Cookie(name, value).setDomain(".goofish.com").setPath("/"));
            }
        });
        if (!cookies.isEmpty()) {
            context.addCookies(cookies);
        }
    }

    private String mergeBrowserCookies(String original, List<Cookie> browserCookies) {
        Map<String, String> merged = new LinkedHashMap<>(XianyuSignUtils.parseCookies(original));
        for (Cookie cookie : browserCookies) {
            if (cookie.name != null && cookie.value != null) {
                merged.put(cookie.name, cookie.value);
            }
        }
        StringBuilder result = new StringBuilder();
        merged.forEach((name, value) -> {
            if (result.length() > 0) result.append("; ");
            result.append(name).append('=').append(value);
        });
        return result.toString();
    }

    private XianyuCookie latestCookie(Long accountId) {
        return cookieMapper.selectOne(new LambdaQueryWrapper<XianyuCookie>()
                .eq(XianyuCookie::getXianyuAccountId, accountId)
                .orderByDesc(XianyuCookie::getCreatedTime)
                .last("LIMIT 1"));
    }

    private void closeSession(Long accountId) {
        BrowserSession session = sessions.remove(accountId);
        if (session != null) {
            browserThread.submit(() -> closeQuietly(session));
        }
    }

    private void closeQuietly(BrowserSession session) {
        try {
            session.context.close();
        } catch (Exception ignored) {
        }
    }

    @PreDestroy
    public void destroy() {
        try {
            browserThread.submit(() -> sessions.values().forEach(this::closeQuietly)).get(10, TimeUnit.SECONDS);
        } catch (Exception ignored) {
        }
        sessions.clear();
        browserThread.shutdownNow();
    }

    private static final class BrowserSession {
        private final BrowserContext context;
        private final Page page;
        private String lastCookieText;

        private BrowserSession(BrowserContext context, Page page, String lastCookieText) {
            this.context = context;
            this.page = page;
            this.lastCookieText = lastCookieText;
        }
    }
}
