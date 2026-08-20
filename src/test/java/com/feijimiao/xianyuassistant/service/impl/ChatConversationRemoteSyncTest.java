package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.controller.dto.*;
import com.feijimiao.xianyuassistant.entity.XianyuAccount;
import com.feijimiao.xianyuassistant.entity.XianyuChatConversation;
import com.feijimiao.xianyuassistant.entity.XianyuOrder;
import com.feijimiao.xianyuassistant.mapper.*;
import com.feijimiao.xianyuassistant.service.XianyuSessionRemoteService;
import com.feijimiao.xianyuassistant.service.XianyuUserProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ChatConversationRemoteSyncTest {
    private ChatConversationServiceImpl service;
    private XianyuAccountMapper accountMapper;
    private XianyuChatConversationMapper conversationMapper;
    private XianyuChatMessageMapper messageMapper;
    private XianyuSessionRemoteService remoteService;
    private XianyuUserProfileService userProfileService;
    private XianyuOrderMapper orderMapper;

    @BeforeEach
    void setUp() {
        service = new ChatConversationServiceImpl();
        accountMapper = mock(XianyuAccountMapper.class);
        conversationMapper = mock(XianyuChatConversationMapper.class);
        messageMapper = mock(XianyuChatMessageMapper.class);
        remoteService = mock(XianyuSessionRemoteService.class);
        userProfileService = mock(XianyuUserProfileService.class);
        orderMapper = mock(XianyuOrderMapper.class);
        ReflectionTestUtils.setField(service, "accountMapper", accountMapper);
        ReflectionTestUtils.setField(service, "conversationMapper", conversationMapper);
        ReflectionTestUtils.setField(service, "chatMessageMapper", messageMapper);
        ReflectionTestUtils.setField(service, "remoteService", remoteService);
        ReflectionTestUtils.setField(service, "userProfileService", userProfileService);
        ReflectionTestUtils.setField(service, "orderMapper", orderMapper);
    }

    @Test
    void conversationSync_writesCacheOnlyAfterRemoteSuccess() {
        XianyuAccount account = account();
        ConversationDTO conversation = new ConversationDTO();
        conversation.setCid("c1@goofish");
        conversation.setAccountId(7L);
        conversation.setUnreadCount(3);
        when(accountMapper.selectById(7L)).thenReturn(account);
        when(remoteService.fetchConversations(7L, "owner", null, 30))
                .thenReturn(new XianyuSessionRemoteService.ConversationPage(
                        List.of(conversation), 123L, false));

        ChatConversationReqDTO request = new ChatConversationReqDTO();
        request.setAccountId(7L);
        request.setPageSize(30);
        var result = service.getConversations(request);

        assertEquals(200, result.getCode());
        verify(conversationMapper).upsert(argThat(value ->
                value.getXianyuAccountId().equals(7L)
                        && value.getCid().equals("c1@goofish")
                        && value.getUnreadCount() == 3));
    }

    @Test
    void conversationSync_remoteFailureDoesNotTouchLocalCache() {
        when(accountMapper.selectById(7L)).thenReturn(account());
        when(remoteService.fetchConversations(anyLong(), anyString(), isNull(), anyInt()))
                .thenThrow(new IllegalStateException("remote failed"));
        ChatConversationReqDTO request = new ChatConversationReqDTO();
        request.setAccountId(7L);

        var result = service.getConversations(request);

        assertEquals(500, result.getCode());
        assertTrue(result.getMsg().contains("remote failed"));
        verifyNoInteractions(conversationMapper);
    }

    @Test
    void profileRetFailureDegradesWithoutDroppingConversationPageAndStopsFurtherLookups() {
        when(accountMapper.selectById(7L)).thenReturn(account());
        ConversationDTO first = new ConversationDTO();
        first.setCid("c1@goofish");
        first.setAccountId(7L);
        first.setSessionType(1);
        ConversationDTO second = new ConversationDTO();
        second.setCid("c2@goofish");
        second.setAccountId(7L);
        second.setSessionType(1);
        ConversationDTO third = new ConversationDTO();
        third.setCid("c3@goofish");
        third.setAccountId(7L);
        third.setSessionType(1);
        when(remoteService.fetchConversations(7L, "owner", null, 30))
                .thenReturn(new XianyuSessionRemoteService.ConversationPage(
                        List.of(first, second, third), 123L, false));
        when(userProfileService.fetchPeerProfile(7L, "c1@goofish", 1))
                .thenReturn(new XianyuUserProfileService.Profile("买家", "avatar"));
        when(userProfileService.fetchPeerProfile(7L, "c2@goofish", 1))
                .thenThrow(new IllegalStateException("FAIL_BIZ_DENIED"));
        ChatConversationReqDTO request = new ChatConversationReqDTO();
        request.setAccountId(7L);
        request.setPageSize(30);

        var result = service.getConversations(request);

        assertEquals(200, result.getCode());
        assertNotNull(result.getData().getProfileWarning());
        verify(userProfileService, never()).fetchPeerProfile(7L, "c3@goofish", 1);
        verify(conversationMapper, times(3)).upsert(any());
    }

    @Test
    void cachedProfileIsReturnedWithoutRepeatedRemoteLookup() {
        when(accountMapper.selectById(7L)).thenReturn(account());
        ConversationDTO conversation = new ConversationDTO();
        conversation.setCid("c1@goofish");
        conversation.setAccountId(7L);
        conversation.setSessionType(1);
        XianyuChatConversation cached = new XianyuChatConversation();
        cached.setPeerUserName("缓存买家");
        cached.setPeerAvatar("cached-avatar");
        when(conversationMapper.findByAccountIdAndCid(7L, "c1@goofish")).thenReturn(cached);
        when(remoteService.fetchConversations(7L, "owner", null, 30))
                .thenReturn(new XianyuSessionRemoteService.ConversationPage(
                        List.of(conversation), 123L, false));

        ChatConversationReqDTO request = new ChatConversationReqDTO();
        request.setAccountId(7L);
        request.setPageSize(30);

        var result = service.getConversations(request);

        assertEquals(200, result.getCode());
        assertEquals("缓存买家", result.getData().getList().get(0).getBuyerUserName());
        assertEquals("cached-avatar", result.getData().getList().get(0).getBuyerAvatar());
        verifyNoInteractions(userProfileService);
        verify(conversationMapper).upsert(argThat(value ->
                "缓存买家".equals(value.getPeerUserName())
                        && "cached-avatar".equals(value.getPeerAvatar())));
    }

    @Test
    void unsupportedHarSessionTypeDoesNotCallProfileApi() {
        when(accountMapper.selectById(7L)).thenReturn(account());
        ConversationDTO conversation = new ConversationDTO();
        conversation.setCid("system@goofish");
        conversation.setAccountId(7L);
        conversation.setSessionType(23);
        when(remoteService.fetchConversations(7L, "owner", null, 30))
                .thenReturn(new XianyuSessionRemoteService.ConversationPage(
                        List.of(conversation), 123L, false));

        ChatConversationReqDTO request = new ChatConversationReqDTO();
        request.setAccountId(7L);
        request.setPageSize(30);

        var result = service.getConversations(request);

        assertEquals(200, result.getCode());
        assertNull(result.getData().getProfileWarning());
        verifyNoInteractions(userProfileService);
        verify(conversationMapper).upsert(any());
    }

    @Test
    void messagesRejectConversationOwnedByAnotherAccountBeforeRemoteCall() {
        when(accountMapper.selectById(7L)).thenReturn(account());
        when(conversationMapper.findByAccountIdAndCid(7L, "foreign@goofish")).thenReturn(null);
        ChatMessageReqDTO request = new ChatMessageReqDTO();
        request.setAccountId(7L);
        request.setCid("foreign@goofish");

        var result = service.getMessages(request);

        assertEquals(403, result.getCode());
        verifyNoInteractions(remoteService);
        verifyNoInteractions(messageMapper);
    }

    @Test
    void systemConversationDoesNotCallUncapturedHistoryProtocol() {
        when(accountMapper.selectById(7L)).thenReturn(account());
        XianyuChatConversation conversation = new XianyuChatConversation();
        conversation.setXianyuAccountId(7L);
        conversation.setCid("system@goofish");
        conversation.setSessionType(23);
        conversation.setLastMessage("系统通知摘要");
        when(conversationMapper.findByAccountIdAndCid(7L, "system@goofish"))
                .thenReturn(conversation);
        ChatMessageReqDTO request = new ChatMessageReqDTO();
        request.setAccountId(7L);
        request.setCid("system@goofish");

        var result = service.getMessages(request);

        assertEquals(200, result.getCode());
        assertFalse(result.getData().getHistoryAvailable());
        assertTrue(result.getData().getHistoryMessage().contains("独立消息协议"));
        verifyNoInteractions(remoteService);
        verifyNoInteractions(messageMapper);
    }

    @Test
    void unavailableOrdinaryHistoryDoesNotWriteMessageCache() {
        when(accountMapper.selectById(7L)).thenReturn(account());
        XianyuChatConversation conversation = new XianyuChatConversation();
        conversation.setXianyuAccountId(7L);
        conversation.setCid("notice@goofish");
        conversation.setSessionType(1);
        when(conversationMapper.findByAccountIdAndCid(7L, "notice@goofish"))
                .thenReturn(conversation);
        when(remoteService.fetchMessages(7L, "owner", "notice@goofish", null, 20))
                .thenReturn(new XianyuSessionRemoteService.MessagePage(
                        List.of(), List.of(), 123L, false, false, "历史不可用"));
        ChatMessageReqDTO request = new ChatMessageReqDTO();
        request.setAccountId(7L);
        request.setCid("notice@goofish");
        request.setPageSize(20);

        var result = service.getMessages(request);

        assertEquals(200, result.getCode());
        assertFalse(result.getData().getHistoryAvailable());
        assertEquals("历史不可用", result.getData().getHistoryMessage());
        verifyNoInteractions(messageMapper);
    }

    @Test
    void remotePaymentHistorySyncsBuyerOrderAfterSuccessfulParse() {
        when(accountMapper.selectById(7L)).thenReturn(account());
        XianyuChatConversation conversation = new XianyuChatConversation();
        conversation.setXianyuAccountId(7L);
        conversation.setCid("buyer@goofish");
        conversation.setSessionType(1);
        when(conversationMapper.findByAccountIdAndCid(7L, "buyer@goofish"))
                .thenReturn(conversation);
        var message = new com.feijimiao.xianyuassistant.entity.XianyuChatMessage();
        message.setXianyuAccountId(7L);
        message.setPnmId("payment.PNM");
        message.setSId("buyer@goofish");
        message.setContentType(26);
        message.setSenderUserId("buyer@goofish");
        message.setXyGoodsId("goods-1");
        message.setReminderUrl("fleamarket://trade?id=order-1&itemId=goods-1");
        message.setMessageTime(2_000L);
        when(remoteService.fetchMessages(7L, "owner", "buyer@goofish", null, 20))
                .thenReturn(new XianyuSessionRemoteService.MessagePage(
                        List.of(), List.of(message), null, false, true, null));
        ChatMessageReqDTO request = new ChatMessageReqDTO();
        request.setAccountId(7L);
        request.setCid("buyer@goofish");
        request.setPageSize(20);

        var result = service.getMessages(request);

        assertEquals(200, result.getCode());
        verify(messageMapper).upsert(message);
        verify(orderMapper).upsertFromMessage(argThat(order ->
                "order-1".equals(order.getOrderId())
                        && "buyer".equals(order.getBuyerUserId())
                        && Integer.valueOf(2).equals(order.getOrderStatus())));
    }

    @Test
    void messageHistoryRemoteFailureDoesNotWriteMessagesOrOrders() {
        when(accountMapper.selectById(7L)).thenReturn(account());
        XianyuChatConversation conversation = new XianyuChatConversation();
        conversation.setXianyuAccountId(7L);
        conversation.setCid("buyer@goofish");
        conversation.setSessionType(1);
        when(conversationMapper.findByAccountIdAndCid(7L, "buyer@goofish"))
                .thenReturn(conversation);
        when(remoteService.fetchMessages(7L, "owner", "buyer@goofish", null, 20))
                .thenThrow(new IllegalStateException("remote history failed"));
        ChatMessageReqDTO request = new ChatMessageReqDTO();
        request.setAccountId(7L);
        request.setCid("buyer@goofish");
        request.setPageSize(20);

        var result = service.getMessages(request);

        assertEquals(500, result.getCode());
        verifyNoInteractions(messageMapper);
        verifyNoInteractions(orderMapper);
    }

    @Test
    void markRead_remoteFailureDoesNotClearLocalUnread() {
        when(accountMapper.selectById(7L)).thenReturn(account());
        XianyuChatConversation conversation = new XianyuChatConversation();
        conversation.setXianyuAccountId(7L);
        conversation.setCid("c1@goofish");
        conversation.setSessionType(1);
        conversation.setLastMessageId("m1.PNM");
        when(conversationMapper.findByAccountIdAndCid(7L, "c1@goofish"))
                .thenReturn(conversation);
        doThrow(new IllegalStateException("remote read failed"))
                .when(remoteService).markRead(7L, "c1@goofish", "m1.PNM");
        MarkConversationReadReqDTO request = new MarkConversationReadReqDTO();
        request.setAccountId(7L);
        request.setCid("c1@goofish");
        request.setLastMessageId("m1.PNM");

        var result = service.markRead(request);

        assertEquals(500, result.getCode());
        verify(conversationMapper, never()).markRead(anyLong(), anyString(), anyLong());
    }

    @Test
    void systemConversationDoesNotCallOrdinaryReadProtocol() {
        when(accountMapper.selectById(7L)).thenReturn(account());
        XianyuChatConversation conversation = new XianyuChatConversation();
        conversation.setXianyuAccountId(7L);
        conversation.setCid("system@goofish");
        conversation.setSessionType(23);
        conversation.setLastMessageId("m1.PNM");
        when(conversationMapper.findByAccountIdAndCid(7L, "system@goofish"))
                .thenReturn(conversation);
        MarkConversationReadReqDTO request = new MarkConversationReadReqDTO();
        request.setAccountId(7L);
        request.setCid("system@goofish");
        request.setLastMessageId("m1.PNM");

        var result = service.markRead(request);

        assertEquals(422, result.getCode());
        verifyNoInteractions(remoteService);
        verify(conversationMapper, never()).markRead(anyLong(), anyString(), anyLong());
    }

    @Test
    void pollUsesWebSocketEventCursorAndAdvancesAcrossSameMillisecond() {
        when(accountMapper.selectById(7L)).thenReturn(account());
        var first = new com.feijimiao.xianyuassistant.entity.XianyuChatMessage();
        first.setId(42L);
        first.setXianyuAccountId(7L);
        first.setPnmId("m42.PNM");
        first.setMessageTime(1_000L);
        var second = new com.feijimiao.xianyuassistant.entity.XianyuChatMessage();
        second.setId(43L);
        second.setXianyuAccountId(7L);
        second.setPnmId("m43.PNM");
        second.setMessageTime(1_000L);
        when(messageMapper.findNewWebSocketMessages(7L, 1_000L, 41L))
                .thenReturn(List.of(first, second));
        PollMessagesReqDTO request = new PollMessagesReqDTO();
        request.setAccountId(7L);
        request.setLastMessageTime(1_000L);
        request.setLastEventId(41L);

        var result = service.pollMessages(request);

        assertEquals(200, result.getCode());
        assertTrue(result.getData().getHasNewMessages());
        assertEquals(1_000L, result.getData().getLatestMessageTime());
        assertEquals(43L, result.getData().getLatestEventId());
        verify(messageMapper).findNewWebSocketMessages(7L, 1_000L, 41L);
    }

    @Test
    void buyerOrders_readsPersistedPaymentOrdersWithNormalizedBuyerAndPaging() {
        when(accountMapper.selectById(7L)).thenReturn(account());
        when(conversationMapper.countByAccountIdAndPeerUserId(7L, "buyer")).thenReturn(1);
        XianyuOrder order = new XianyuOrder();
        order.setOrderId("order-1");
        order.setBuyerUserId("buyer");
        order.setOrderStatus(2);
        order.setOrderStatusText("等待卖家发货");
        order.setOrderPayTime(2_000L);
        when(orderMapper.selectBuyerOrders(7L, "buyer", 20, 20)).thenReturn(List.of(order));
        when(orderMapper.countBuyerOrders(7L, "buyer")).thenReturn(21L);
        BuyerOrdersReqDTO request = new BuyerOrdersReqDTO();
        request.setAccountId(7L);
        request.setBuyerUserId("buyer@goofish");
        request.setPageNum(2);
        request.setPageSize(20);

        var result = service.getBuyerOrders(request);

        assertEquals(200, result.getCode());
        assertEquals(2, result.getData().getTotalPage());
        assertEquals("order-1", result.getData().getList().get(0).getOrderId());
        verify(orderMapper).selectBuyerOrders(7L, "buyer", 20, 20);
    }

    @Test
    void buyerOrders_emptyResultReturnsStableEmptyPage() {
        when(accountMapper.selectById(7L)).thenReturn(account());
        when(conversationMapper.countByAccountIdAndPeerUserId(7L, "buyer")).thenReturn(1);
        when(orderMapper.selectBuyerOrders(7L, "buyer", 10, 0)).thenReturn(List.of());
        when(orderMapper.countBuyerOrders(7L, "buyer")).thenReturn(0L);
        BuyerOrdersReqDTO request = new BuyerOrdersReqDTO();
        request.setAccountId(7L);
        request.setBuyerUserId("buyer");

        var result = service.getBuyerOrders(request);

        assertEquals(200, result.getCode());
        assertTrue(result.getData().getList().isEmpty());
        assertEquals(0, result.getData().getTotalCount());
        assertEquals(0, result.getData().getTotalPage());
    }

    private XianyuAccount account() {
        XianyuAccount account = new XianyuAccount();
        account.setId(7L);
        account.setUnb("owner");
        account.setAccountNote("测试账号");
        return account;
    }
}
