package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.config.WebSocketConfig;
import com.feijimiao.xianyuassistant.entity.XianyuAccount;
import com.feijimiao.xianyuassistant.entity.XianyuCookie;
import com.feijimiao.xianyuassistant.exception.CookieExpiredException;
import com.feijimiao.xianyuassistant.mapper.XianyuAccountMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuCookieMapper;
import com.feijimiao.xianyuassistant.service.CookieRefreshService;
import com.feijimiao.xianyuassistant.service.OperationLogService;
import com.feijimiao.xianyuassistant.service.WebSocketService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CredentialRefreshRegressionTest {

    @Test
    void browserRefreshCooldownReusesRecentSuccess() {
        CookieRefreshServiceImpl service = new CookieRefreshServiceImpl();
        @SuppressWarnings("unchecked")
        Map<Long, Long> lastRefreshTimes =
                (Map<Long, Long>) ReflectionTestUtils.getField(service, "lastBrowserRefreshTime");
        lastRefreshTimes.put(3L, System.currentTimeMillis());

        Boolean result = ReflectionTestUtils.invokeMethod(service, "refreshCookieWithBrowser", 3L);

        assertTrue(Boolean.TRUE.equals(result));
    }

    @Test
    void connectedAccountStillRunsCookieKeepAlive() {
        TokenRefreshServiceImpl service = org.mockito.Mockito.spy(new TokenRefreshServiceImpl());
        XianyuAccountMapper accountMapper = mock(XianyuAccountMapper.class);
        CookieRefreshService cookieRefreshService = mock(CookieRefreshService.class);
        com.feijimiao.xianyuassistant.service.BrowserCookieKeepAliveService browserKeepAliveService =
                mock(com.feijimiao.xianyuassistant.service.BrowserCookieKeepAliveService.class);
        OperationLogService operationLogService = mock(OperationLogService.class);
        WebSocketService webSocketService = mock(WebSocketService.class);
        WebSocketConfig config = mock(WebSocketConfig.class);
        XianyuAccount account = new XianyuAccount();
        account.setId(3L);
        account.setStatus(1);

        when(config.getCredentialRefreshMinMinutes()).thenReturn(60);
        when(config.getCredentialRefreshMaxMinutes()).thenReturn(90);
        when(accountMapper.selectList(null)).thenReturn(List.of(account));
        when(webSocketService.isConnected(3L)).thenReturn(true);
        when(browserKeepAliveService.keepAlive(3L)).thenReturn(true);
        org.mockito.Mockito.doReturn(true).when(service).refreshMh5tkToken(3L);
        ReflectionTestUtils.setField(service, "accountMapper", accountMapper);
        ReflectionTestUtils.setField(service, "cookieRefreshService", cookieRefreshService);
        ReflectionTestUtils.setField(service, "browserCookieKeepAliveService", browserKeepAliveService);
        ReflectionTestUtils.setField(service, "operationLogService", operationLogService);
        ReflectionTestUtils.setField(service, "webSocketService", webSocketService);
        ReflectionTestUtils.setField(service, "webSocketConfig", config);

        service.scheduledCookieKeepAlive();

        verify(browserKeepAliveService).keepAlive(3L);
        verify(cookieRefreshService, never()).refreshTokenKeepAlive(anyLong());
        verify(cookieRefreshService, never()).refreshCookie(anyLong());
    }

    @Test
    void tokenRefreshFailureKeepsCurrentWebSocketConnected() {
        WebSocketServiceImpl service = org.mockito.Mockito.spy(new WebSocketServiceImpl());
        com.feijimiao.xianyuassistant.service.WebSocketTokenService tokenService =
                mock(com.feijimiao.xianyuassistant.service.WebSocketTokenService.class);
        WebSocketConfig config = mock(WebSocketConfig.class);
        when(tokenService.refreshToken(3L)).thenReturn(null);
        when(config.getTokenRefreshInterval()).thenReturn(3600);
        when(config.getTokenRetryInterval()).thenReturn(300);
        ReflectionTestUtils.setField(service, "tokenService", tokenService);
        ReflectionTestUtils.setField(service, "config", config);

        ReflectionTestUtils.invokeMethod(service, "refreshTokenAndReconnect", 3L);

        verify(service, never()).stopWebSocket(3L);
        verify(service, never()).startWebSocketWithToken(anyLong(), any());
        @SuppressWarnings("unchecked")
        Map<Long, Long> refreshTimes =
                (Map<Long, Long>) ReflectionTestUtils.getField(service, "lastTokenRefreshTimes");
        long retryInSeconds = 3600 - (System.currentTimeMillis() / 1000 - refreshTimes.get(3L));
        assertTrue(retryInSeconds >= 295 && retryInSeconds <= 300);
    }

    @Test
    void tokenRefreshSucceedsBeforeOldConnectionIsStopped() {
        WebSocketServiceImpl service = org.mockito.Mockito.spy(new WebSocketServiceImpl());
        com.feijimiao.xianyuassistant.service.WebSocketTokenService tokenService =
                mock(com.feijimiao.xianyuassistant.service.WebSocketTokenService.class);
        when(tokenService.refreshToken(3L)).thenReturn("new-token");
        org.mockito.Mockito.doReturn(true).when(service).stopWebSocket(3L);
        org.mockito.Mockito.doReturn(true).when(service).startWebSocketWithToken(3L, "new-token");
        ReflectionTestUtils.setField(service, "tokenService", tokenService);

        ReflectionTestUtils.invokeMethod(service, "refreshTokenAndReconnect", 3L);

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(tokenService, service);
        order.verify(tokenService).refreshToken(3L);
        order.verify(service).stopWebSocket(3L);
        order.verify(service).startWebSocketWithToken(3L, "new-token");
    }

    @Test
    void secondSessionExpiryStopsInsteadOfResettingRetryLoop() {
        WebSocketTokenServiceImpl service = new WebSocketTokenServiceImpl();
        XianyuCookieMapper cookieMapper = mock(XianyuCookieMapper.class);
        XianyuAccountMapper accountMapper = mock(XianyuAccountMapper.class);
        CookieRefreshService cookieRefreshService = mock(CookieRefreshService.class);
        OperationLogService operationLogService = mock(OperationLogService.class);
        XianyuCookie cookie = new XianyuCookie();
        cookie.setCookieStatus(1);

        when(cookieMapper.selectOne(any())).thenReturn(cookie);
        ReflectionTestUtils.setField(service, "xianyuCookieMapper", cookieMapper);
        ReflectionTestUtils.setField(service, "xianyuAccountMapper", accountMapper);
        ReflectionTestUtils.setField(service, "cookieRefreshService", cookieRefreshService);
        ReflectionTestUtils.setField(service, "operationLogService", operationLogService);

        assertThrows(CookieExpiredException.class, () ->
                ReflectionTestUtils.invokeMethod(
                        service,
                        "handleTokenFailure",
                        3L,
                        0,
                        1,
                        "FAIL_SYS_SESSION_EXPIRED::Session过期",
                        "Token API调用失败"
                )
        );

        verify(cookieRefreshService, never()).refreshCookie(anyLong());
    }
}
