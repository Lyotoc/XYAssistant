package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.controller.dto.QRLoginSession;
import com.feijimiao.xianyuassistant.controller.dto.QRStatusResponse;
import com.feijimiao.xianyuassistant.service.AccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

@DisplayName("二维码登录服务单元测试")
class QRLoginServiceImplTest {

    private QRLoginServiceImpl qrLoginService;
    private AccountService accountService;
    private Map<String, QRLoginSession> sessions;

    @BeforeEach
    void setUp() throws Exception {
        qrLoginService = new QRLoginServiceImpl();
        accountService = mock(AccountService.class);
        ReflectionTestUtils.setField(qrLoginService, "accountService", accountService);

        sessions = new ConcurrentHashMap<>();
        Field f = QRLoginServiceImpl.class.getDeclaredField("sessions");
        f.setAccessible(true);
        f.set(qrLoginService, sessions);
    }

    private QRLoginSession newSession(String sessionId, String status) {
        QRLoginSession session = new QRLoginSession(sessionId);
        session.setStatus(status);
        return session;
    }

    @Test
    @DisplayName("queryState等待扫码返回pending状态")
    void getSessionStatus_waiting_returnsPending() {
        sessions.put("s1", newSession("s1", "waiting"));

        QRStatusResponse resp = qrLoginService.getSessionStatus("s1");

        assertEquals("pending", resp.getStatus());
        assertEquals("等待扫码...", resp.getMessage());
    }

    @Test
    @DisplayName("queryState已扫码等待确认返回scanned状态")
    void getSessionStatus_scanned_returnsScanned() {
        sessions.put("s4", newSession("s4", "scanned"));

        QRStatusResponse resp = qrLoginService.getSessionStatus("s4");

        assertEquals("scanned", resp.getStatus());
        assertEquals("已扫码，等待确认...", resp.getMessage());
    }

    @Test
    @DisplayName("queryState扫码成功返回Cookie与UNB")
    void getSessionStatus_success_returnsCookieAndUnb() {
        QRLoginSession session = newSession("s2", "success");
        session.setUnb("unb123");
        Map<String, String> cookies = new HashMap<>();
        cookies.put("unb", "unb123");
        cookies.put("cookie", "v1");
        session.setCookies(cookies);
        sessions.put("s2", session);

        QRStatusResponse resp = qrLoginService.getSessionStatus("s2");

        assertEquals("confirmed", resp.getStatus());
        assertEquals("unb123", resp.getUnb());
        assertNotNull(resp.getCookies());
        assertTrue(resp.getCookies().contains("unb123"));
    }

    @Test
    @DisplayName("queryState会话不存在返回not_found")
    void getSessionStatus_unknown_returnsNotFound() {
        QRStatusResponse resp = qrLoginService.getSessionStatus("not-exist");

        assertEquals("not_found", resp.getStatus());
        assertEquals("会话不存在或已过期", resp.getMessage());
    }

    @Test
    @DisplayName("saveCookie会话成功时返回Cookie映射")
    void getSessionCookies_successSession_returnsMap() {
        QRLoginSession session = newSession("s3", "success");
        session.setUnb("unb3");
        Map<String, String> cookies = new HashMap<>();
        cookies.put("unb", "unb3");
        session.setCookies(cookies);
        sessions.put("s3", session);

        Map<String, String> result = qrLoginService.getSessionCookies("s3");

        assertNotNull(result);
        assertEquals("unb3", result.get("unb"));
    }

    @Test
    @DisplayName("saveCookie非法会话返回null")
    void getSessionCookies_invalidSession_returnsNull() {
        Map<String, String> result = qrLoginService.getSessionCookies("missing");

        assertNull(result);
    }

    @Test
    @DisplayName("cleanupExpired清理已过期会话")
    void cleanupExpiredSessions_removesExpired() throws Exception {
        QRLoginSession expired = newSession("e1", "waiting");
        Field ct = QRLoginSession.class.getDeclaredField("createdTime");
        ct.setAccessible(true);
        ct.setLong(expired, System.currentTimeMillis() - 400000);
        QRLoginSession fresh = newSession("e2", "waiting");
        sessions.put("e1", expired);
        sessions.put("e2", fresh);

        qrLoginService.cleanupExpiredSessions();

        assertFalse(sessions.containsKey("e1"));
        assertTrue(sessions.containsKey("e2"));
    }
}