package com.feijimiao.xianyuassistant.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 通知 SSE 推送服务
 * <p>维护客户端 SSE 连接，后端检测到事件后通过 broadcast 实时推给前端弹 Toast。</p>
 * <p>长连 + 30s 心跳保活，断线由前端 EventSource 自动重连。</p>
 */
@Slf4j
@Service
public class NotificationSseService {

    private final CopyOnWriteArrayList<SseEmitterEntry> emitters = new CopyOnWriteArrayList<>();
    private static final long SSE_TIMEOUT = 0L; // 长连不超时
    private static final ObjectMapper JSON = new ObjectMapper();

    /**
     * 客户端订阅
     */
    public SseEmitter subscribe(String clientId) {
        if (clientId == null || clientId.isEmpty()) {
            clientId = "c-" + System.currentTimeMillis();
        }
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
        SseEmitterEntry entry = new SseEmitterEntry(clientId, emitter);
        emitters.add(entry);

        emitter.onCompletion(() -> remove(entry));
        emitter.onError(e -> remove(entry));
        emitter.onTimeout(() -> remove(entry));

        // 发送 connected 事件，让前端知道订阅成功并确认 clientId
        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data("{\"clientId\":\"" + clientId + "\"}"));
        } catch (Exception e) {
            remove(entry);
        }
        log.info("SSE 客户端订阅: clientId={}, 当前连接数={}", clientId, emitters.size());
        return emitter;
    }

    /**
     * 广播事件给所有连接（可跳过发起方客户端，避免纯前端检测场景双弹）
     *
     * @param sticky true=前端用持久化 toast（右上角、点X关闭，不自动消失）；false/null=自动消失 toast
     */
    public void broadcast(String eventType, String title, String content, String contextKey, String skipClientId, Boolean sticky) {
        if (emitters.isEmpty()) {
            return;
        }
        String payload = buildPayload(eventType, title, content, contextKey, sticky != null && sticky);
        for (SseEmitterEntry entry : emitters) {
            if (skipClientId != null && skipClientId.equals(entry.clientId)) {
                continue;
            }
            try {
                entry.emitter.send(SseEmitter.event().name("event").data(payload));
            } catch (Exception e) {
                remove(entry);
            }
        }
    }

    /**
     * 兼容重载（sticky=false）
     */
    public void broadcast(String eventType, String title, String content, String contextKey, String skipClientId) {
        broadcast(eventType, title, content, contextKey, skipClientId, false);
    }

    /**
     * 定时心跳（每 30s），防止 NAT/防火墙超时断连
     */
    @Scheduled(fixedRate = 30000)
    public void sendHeartbeat() {
        if (emitters.isEmpty()) {
            return;
        }
        for (SseEmitterEntry entry : emitters) {
            try {
                entry.emitter.send(SseEmitter.event().name("ping").data(""));
            } catch (Exception e) {
                remove(entry);
            }
        }
    }

    /**
     * 获取当前连接数
     */
    public int getConnectionCount() {
        return emitters.size();
    }

    private String buildPayload(String eventType, String title, String content, String contextKey, boolean sticky) {
        try {
            Map<String, Object> map = new HashMap<>();
            map.put("type", eventType);
            map.put("title", title);
            map.put("content", content);
            map.put("contextKey", contextKey);
            map.put("sticky", sticky);
            return JSON.writeValueAsString(map);
        } catch (Exception e) {
            // fallback 简单拼接
            return "{\"type\":\"" + eventType + "\",\"title\":\"" + title
                    + "\",\"content\":\"" + content + "\",\"contextKey\":\"" + contextKey
                    + "\",\"sticky\":" + sticky + "}";
        }
    }

    private void remove(SseEmitterEntry entry) {
        if (emitters.remove(entry)) {
            log.debug("SSE 连接移除: clientId={}, 当前连接数={}", entry.clientId, emitters.size());
        }
    }

    @Data
    @AllArgsConstructor
    private static class SseEmitterEntry {
        private String clientId;
        private SseEmitter emitter;
    }
}
