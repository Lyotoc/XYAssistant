package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.entity.XianyuChatMessage;
import com.feijimiao.xianyuassistant.service.WebSocketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class XianyuSessionRemoteServiceImplTest {
    private WebSocketService webSocketService;
    private XianyuSessionRemoteServiceImpl service;

    @BeforeEach
    void setUp() {
        webSocketService = mock(WebSocketService.class);
        service = new XianyuSessionRemoteServiceImpl();
        ReflectionTestUtils.setField(service, "webSocketService", webSocketService);
    }

    @Test
    void fetchConversations_parsesHarShapeAndUsesRealCursorProtocol() {
        Map<String, Object> message = Map.of(
                "messageId", "m1.PNM",
                "cid", "c1@goofish",
                "createAt", 1234L,
                "content", customText("hello"),
                "extension", Map.of("senderUserId", "buyer@goofish", "reminderTitle", "买家")
        );
        Map<String, Object> conversation = Map.of(
                "singleChatConversation", Map.of(
                        "cid", "c1@goofish",
                        "bizType", "1",
                        "pairFirst", "owner@goofish",
                        "pairSecond", "buyer@goofish",
                        "extension", Map.of("itemId", "item1", "itemTitle", "商品",
                                "squadName_buyer", "买家")
                ),
                "lastMessage", Map.of("message", message),
                "redPoint", 2,
                "topRank", 0,
                "visible", 1
        );
        when(webSocketService.request(eq(7L), anyString(), any()))
                .thenReturn(success(Map.of(
                        "nextCursor", 1200L,
                        "hasMore", true,
                        "userConvs", List.of(Map.of("singleChatUserConversation", conversation))
                )));

        var result = service.fetchConversations(7L, "owner", null, 30);

        assertEquals(1, result.getConversations().size());
        assertEquals("c1@goofish", result.getConversations().get(0).getCid());
        assertEquals("buyer", result.getConversations().get(0).getBuyerUserId());
        assertEquals("hello", result.getConversations().get(0).getLastMessage());
        assertEquals(2, result.getConversations().get(0).getUnreadCount());
        assertTrue(result.isHasMore());
        assertEquals(1200L, result.getNextCursor());

        ArgumentCaptor<Object> body = ArgumentCaptor.forClass(Object.class);
        verify(webSocketService).request(eq(7L),
                eq("/r/Conversation/listNewestPagination"), body.capture());
        assertEquals(List.of(9_007_199_254_740_991L, 30), body.getValue());
    }

    @Test
    void fetchConversations_propagatesBusinessFailureIncludingLoginExpiry() {
        when(webSocketService.request(anyLong(), anyString(), any()))
                .thenReturn(Map.of("code", 401, "message", "expired"));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.fetchConversations(7L, "owner", null, 30));

        assertTrue(error.getMessage().contains("登录已过期"));
    }

    @Test
    void fetchConversations_propagatesNetworkFailure() {
        when(webSocketService.request(anyLong(), anyString(), any()))
                .thenThrow(new IllegalStateException("network down"));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.fetchConversations(7L, "owner", null, 30));

        assertEquals("network down", error.getMessage());
    }

    @Test
    void fetchMessages_rejectsMalformedJsonBeforeReturningCacheRows() {
        Map<String, Object> message = Map.of(
                "messageId", "m1.PNM",
                "cid", "c1@goofish",
                "createAt", 1234L,
                "sender", Map.of("uid", "buyer@goofish"),
                "content", Map.of("custom", Map.of("data",
                        Base64.getEncoder().encodeToString("{broken".getBytes(StandardCharsets.UTF_8))))
        );
        when(webSocketService.request(anyLong(), anyString(), any()))
                .thenReturn(success(Map.of("nextCursor", 1L, "hasMore", false,
                        "userMessageModels", List.of(Map.of("message", message)))));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.fetchMessages(7L, "owner", "c1@goofish", null, 20));

        assertTrue(error.getMessage().contains("JSON"));
    }

    @Test
    void fetchMessages_missingHarMessageListIsExplicitlyUnavailable() {
        when(webSocketService.request(anyLong(), anyString(), any()))
                .thenReturn(success(Map.of("nextCursor", 1L, "hasMore", false)));

        var result = service.fetchMessages(7L, "owner", "system@goofish", null, 20);

        assertFalse(result.isHistoryAvailable());
        assertTrue(result.getMessages().isEmpty());
        assertTrue(result.getCacheMessages().isEmpty());
        assertTrue(result.getHistoryMessage().contains("未对该会话提供"));
    }

    @Test
    void fetchMessages_marksCacheRowsAsRemoteHistory() {
        Map<String, Object> message = Map.of(
                "messageId", "m1.PNM",
                "cid", "c1@goofish",
                "createAt", 1234L,
                "sender", Map.of("uid", "buyer@goofish"),
                "content", customText("hello")
        );
        when(webSocketService.request(anyLong(), anyString(), any()))
                .thenReturn(success(Map.of("nextCursor", 1L, "hasMore", false,
                        "userMessageModels", List.of(Map.of("message", message)))));

        var result = service.fetchMessages(7L, "owner", "c1@goofish", null, 20);

        assertTrue(result.isHistoryAvailable());
        assertEquals(1, result.getCacheMessages().size());
        assertEquals(XianyuChatMessage.SOURCE_REMOTE_HISTORY,
                result.getCacheMessages().get(0).getMessageSource());
    }

    @Test
    void markRead_requiresBothRemoteOperationsToSucceed() {
        when(webSocketService.request(anyLong(), anyString(), any()))
                .thenReturn(Map.of("code", 200))
                .thenReturn(Map.of("code", 500, "message", "read failed"));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.markRead(7L, "c1@goofish", "m1.PNM"));

        assertTrue(error.getMessage().contains("read failed"));
        verify(webSocketService).request(eq(7L), eq("/r/Conversation/clearRedPoint"), any());
        verify(webSocketService).request(eq(7L), eq("/r/MessageStatus/read"), any());
    }

    private Map<String, Object> customText(String text) {
        String json = "{\"contentType\":1,\"text\":{\"text\":\"" + text + "\"}}";
        return Map.of("custom", Map.of("data",
                Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8))));
    }

    private Map<String, Object> success(Map<String, Object> body) {
        return Map.of("code", 200, "body", body);
    }
}
