package com.feijimiao.xianyuassistant.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.feijimiao.xianyuassistant.utils.AccountDisplayNameUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class WebSocketInitializerTest {
    private WebSocketInitializer initializer;
    private XianyuWebSocketClient client;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach void setUp() {
        initializer = new WebSocketInitializer(); client = mock(XianyuWebSocketClient.class);
        AccountDisplayNameUtils names = mock(AccountDisplayNameUtils.class); when(names.getDisplayName(anyString())).thenReturn("测试账号");
        ReflectionTestUtils.setField(initializer, "displayNameUtils", names);
    }

    @Test @DisplayName("注册消息字段正确")
    void registrationMessageFields_correct() throws Exception {
        initializer.sendRegistrationMessage(client, "token", "device", "1");
        Map<?, ?> json = captureOne(); Map<?, ?> headers = (Map<?, ?>) json.get("headers");
        assertEquals("/reg", json.get("lwp")); assertEquals("token", headers.get("token")); assertEquals("device", headers.get("did")); assertNotNull(headers.get("mid"));
    }

    @Test @DisplayName("同步状态消息字段正确")
    void syncStatusMessageFields_correct() throws Exception {
        long before = System.currentTimeMillis(); initializer.sendSyncStatusMessage(client, "1"); long after = System.currentTimeMillis();
        Map<?, ?> json = captureOne(); Map<?, ?> item = (Map<?, ?>) ((List<?>) json.get("body")).get(0); long timestamp = ((Number) item.get("timestamp")).longValue();
        assertEquals("/r/SyncStatus/ackDiff", json.get("lwp")); assertTrue(timestamp >= before && timestamp <= after); assertEquals(timestamp * 1000, ((Number) item.get("pts")).longValue());
    }

    @Test @DisplayName("注册与同步发送顺序保持不变")
    void registrationAndSync_orderPreserved() throws Exception {
        initializer.initialize(client, "token", "device", "1"); ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class); verify(client, times(2)).send(captor.capture());
        assertEquals("/reg", mapper.readValue(captor.getAllValues().get(0), Map.class).get("lwp"));
        assertEquals("/r/SyncStatus/ackDiff", mapper.readValue(captor.getAllValues().get(1), Map.class).get("lwp"));
    }

    @Test @DisplayName("发送失败不向调用者抛出异常")
    void sendFailure_doesNotThrowToCaller() {
        doThrow(new IllegalStateException("closed")).when(client).send(anyString());
        assertDoesNotThrow(() -> initializer.sendRegistrationMessage(client, "token", "device", "1"));
        assertDoesNotThrow(() -> initializer.sendSyncStatusMessage(client, "1"));
    }

    private Map<?, ?> captureOne() throws Exception { ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class); verify(client).send(captor.capture()); return mapper.readValue(captor.getValue(), Map.class); }
}
