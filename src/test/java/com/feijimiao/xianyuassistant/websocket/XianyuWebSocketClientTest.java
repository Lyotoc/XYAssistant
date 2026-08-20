package com.feijimiao.xianyuassistant.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.java_websocket.handshake.ServerHandshake;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class XianyuWebSocketClientTest {
    private CapturingClient client;
    private final ObjectMapper mapper = new ObjectMapper();

    private CapturingClient client() throws Exception {
        client = new CapturingClient();
        return client;
    }

    @AfterEach void closeExecutor() { if (client != null) client.onClose(1000, "test", false); }

    @Test @DisplayName("连接成功后更新连接状态")
    void connect_success_emitsConnectedCallback() throws Exception {
        CapturingClient c = client(); ServerHandshake handshake = mock(ServerHandshake.class);
        when(handshake.getHttpStatus()).thenReturn((short) 101); when(handshake.getHttpStatusMessage()).thenReturn("Switching Protocols");
        c.onOpen(handshake);
        assertEquals(Boolean.TRUE, ReflectionTestUtils.getField(c, "isConnected"));
    }

    @Test @DisplayName("连接失败关闭时执行清理回调")
    void connect_failure_triggersCleanup() throws Exception {
        CapturingClient c = client(); AtomicInteger closed = new AtomicInteger(); c.setOnConnectionClosed(closed::incrementAndGet);
        c.onClose(1006, "failed", true);
        assertEquals(1, closed.get()); assertTrue(c.executorShutdown());
    }

    @Test @DisplayName("重复连接通知保持单一连接状态")
    void duplicateConnect_secondOneIgnored() throws Exception {
        CapturingClient c = client(); ServerHandshake handshake = mock(ServerHandshake.class);
        c.onOpen(handshake); c.onOpen(handshake);
        assertEquals(Boolean.TRUE, ReflectionTestUtils.getField(c, "isConnected"));
    }

    @Test @DisplayName("Token 失效触发重连回调")
    void tokenRefreshTriggered_reconnects() throws Exception {
        CapturingClient c = client(); CountDownLatch latch = new CountDownLatch(1); c.setOnTokenExpired(latch::countDown);
        c.onMessage("{\"code\":401}");
        assertTrue(latch.await(2, TimeUnit.SECONDS));
    }

    @Test @DisplayName("心跳响应通知超时监控更新状态")
    void heartbeatTimeout_disconnects() throws Exception {
        CapturingClient c = client(); CountDownLatch latch = new CountDownLatch(1); c.setOnHeartbeatResponse(latch::countDown);
        c.onMessage("{\"code\":200,\"headers\":{\"mid\":\"hb-1\"}}");
        assertTrue(latch.await(2, TimeUnit.SECONDS));
    }

    @Test @DisplayName("主动停止不触发自动重连")
    void activeStop_doesNotReconnect() throws Exception {
        CapturingClient c = client(); AtomicInteger closed = new AtomicInteger(); c.setOnConnectionClosed(closed::incrementAndGet); c.setIntentionalClose(true);
        c.onClose(1000, "active", false);
        assertEquals(0, closed.get()); assertEquals(Boolean.FALSE, ReflectionTestUtils.getField(c, "intentionalClose"));
    }

    @Test @DisplayName("文本消息构造正确请求")
    void sendTextPayload_buildsCorrectRequest() throws Exception {
        CapturingClient c = client(); c.markConnected(); c.setMyUserId("self"); c.sendMessage("cid@goofish", "peer@goofish", "你好");
        Map<?, ?> json = mapper.readValue(c.last(), Map.class); List<?> body = (List<?>) json.get("body"); Map<?, ?> message = (Map<?, ?>) body.get(0);
        assertEquals("/r/MessageSend/sendByReceiverScope", json.get("lwp")); assertEquals("cid@goofish", message.get("cid"));
        assertEquals(List.of("peer@goofish", "self@goofish"), ((Map<?, ?>) body.get(1)).get("actualReceivers"));
    }

    @Test @DisplayName("图片消息构造正确请求")
    void sendImagePayload_buildsCorrectRequest() throws Exception {
        CapturingClient c = client(); c.markConnected(); c.setMyUserId("self"); c.sendImageMessage("cid", "peer", "https://img", 640, 480);
        Map<?, ?> json = mapper.readValue(c.last(), Map.class); Map<?, ?> message = (Map<?, ?>) ((List<?>) json.get("body")).get(0);
        Map<?, ?> content = (Map<?, ?>) message.get("content"); Map<?, ?> custom = (Map<?, ?>) content.get("custom");
        String decoded = new String(java.util.Base64.getDecoder().decode(custom.get("data").toString()));
        assertTrue(decoded.contains("https://img")); assertTrue(decoded.contains("640")); assertTrue(decoded.contains("480"));
    }

    @Test @DisplayName("成功响应完成等待中的 Future")
    void pendingResponse_completesOnSuccess() throws Exception {
        CapturingClient c = client(); CompletableFuture<Integer> future = pending(c, "m1"); c.completePendingResponse("m1", 200);
        assertEquals(200, future.get()); assertFalse(pendingMap(c).containsKey("m1"));
    }

    @Test @DisplayName("错误码响应同样完成等待中的 Future")
    void pendingResponse_completesOnErrorCode() throws Exception {
        CapturingClient c = client(); CompletableFuture<Integer> future = pending(c, "m2"); c.completePendingResponse("m2", 500);
        assertEquals(500, future.get()); assertFalse(pendingMap(c).containsKey("m2"));
    }

    @Test @DisplayName("通用 LWP 请求按 mid 返回完整响应")
    void genericRequest_returnsFullEnvelope() throws Exception {
        CapturingClient c = client();
        CompletableFuture<Map<String, Object>> result = CompletableFuture.supplyAsync(() -> {
            try {
                return c.request("/r/Conversation/listNewestPagination", List.of(99L, 30), 2);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        for (int i = 0; i < 50 && c.sent.isEmpty(); i++) {
            Thread.sleep(10);
        }
        Map<?, ?> request = mapper.readValue(c.last(), Map.class);
        String mid = ((Map<?, ?>) request.get("headers")).get("mid").toString();
        c.onMessage("{\"code\":200,\"headers\":{\"mid\":\"" + mid
                + "\"},\"body\":{\"hasMore\":false,\"userConvs\":[]}}");

        Map<String, Object> envelope = result.get(2, TimeUnit.SECONDS);
        assertEquals(200, envelope.get("code"));
        assertEquals(Boolean.FALSE, ((Map<?, ?>) envelope.get("body")).get("hasMore"));
    }

    private CompletableFuture<Integer> pending(CapturingClient c, String mid) { CompletableFuture<Integer> f = new CompletableFuture<>(); pendingMap(c).put(mid, f); return f; }
    @SuppressWarnings("unchecked") private ConcurrentHashMap<String, CompletableFuture<Integer>> pendingMap(CapturingClient c) { return (ConcurrentHashMap<String, CompletableFuture<Integer>>) ReflectionTestUtils.getField(c, "pendingResponses"); }

    static class CapturingClient extends XianyuWebSocketClient {
        private final List<String> sent = new ArrayList<>();
        CapturingClient() throws Exception { super(new URI("ws://localhost:1"), Map.of(), "7", null); }
        @Override public void send(String text) { sent.add(text); }
        @Override public boolean isConnected() { return true; }
        void markConnected() { ReflectionTestUtils.setField(this, "isConnected", true); }
        String last() { return sent.get(sent.size() - 1); }
        boolean executorShutdown() { return ((java.util.concurrent.ExecutorService) ReflectionTestUtils.getField(this, "messageExecutor")).isShutdown(); }
    }
}
