package com.feijimiao.xianyuassistant.event.chatMessageEvent.lister;

import com.feijimiao.xianyuassistant.entity.XianyuChatMessage;
import com.feijimiao.xianyuassistant.entity.XianyuOrder;
import com.feijimiao.xianyuassistant.event.chatMessageEvent.ChatMessageData;
import com.feijimiao.xianyuassistant.event.chatMessageEvent.ChatMessageReceivedEvent;
import com.feijimiao.xianyuassistant.mapper.XianyuChatMessageMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuOrderMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("聊天消息保存监听器测试")
class ChatMessageEventSaveListenerTest {

    private ChatMessageEventSaveListener saveListener;
    private XianyuChatMessageMapper chatMessageMapper;
    private XianyuOrderMapper orderMapper;

    @BeforeEach
    void setUp() {
        saveListener = new ChatMessageEventSaveListener();
        chatMessageMapper = mock(XianyuChatMessageMapper.class);
        orderMapper = mock(XianyuOrderMapper.class);
        ReflectionTestUtils.setField(saveListener, "chatMessageMapper", chatMessageMapper);
        ReflectionTestUtils.setField(saveListener, "orderMapper", orderMapper);
    }

    @Test
    @DisplayName("处理合法消息 - 消息不存在时执行插入持久化")
    void onEvent_validMessage_persists() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setPnmId("pnm_001");
        data.setContentType(1);
        data.setMsgContent("Hello");

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);

        when(chatMessageMapper.findByPnmId(1L, "pnm_001")).thenReturn(null);
        when(chatMessageMapper.insert(any(XianyuChatMessage.class))).thenReturn(1);

        saveListener.handleChatMessageReceived(event);

        verify(chatMessageMapper).findByPnmId(1L, "pnm_001");
        ArgumentCaptor<XianyuChatMessage> inserted = ArgumentCaptor.forClass(XianyuChatMessage.class);
        verify(chatMessageMapper).insert(inserted.capture());
        org.junit.jupiter.api.Assertions.assertEquals(
                XianyuChatMessage.SOURCE_WEBSOCKET, inserted.getValue().getMessageSource());
    }

    @Test
    @DisplayName("处理重复消息 - 消息已存在时直接跳过")
    void onEvent_duplicateMessage_dedupesByUniqueKey() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setPnmId("pnm_001");

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);
        XianyuChatMessage existing = new XianyuChatMessage();

        when(chatMessageMapper.findByPnmId(1L, "pnm_001")).thenReturn(existing);

        saveListener.handleChatMessageReceived(event);

        verify(chatMessageMapper).findByPnmId(1L, "pnm_001");
        verify(chatMessageMapper, never()).insert(any(XianyuChatMessage.class));
    }

    @Test
    @DisplayName("插入数据库返回0行 - 正确处理并记录日志")
    void onEvent_insertReturnsZero_handles() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setPnmId("pnm_001");

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);

        when(chatMessageMapper.findByPnmId(1L, "pnm_001")).thenReturn(null);
        when(chatMessageMapper.insert(any(XianyuChatMessage.class))).thenReturn(0);

        saveListener.handleChatMessageReceived(event);

        verify(chatMessageMapper).findByPnmId(1L, "pnm_001");
        verify(chatMessageMapper).insert(any(XianyuChatMessage.class));
    }

    @Test
    @DisplayName("插入抛出数据库异常 - 异常被捕获且吞掉不抛出")
    void onEvent_dbError_loggedAndSwallowed() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setPnmId("pnm_001");

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);

        when(chatMessageMapper.findByPnmId(1L, "pnm_001")).thenThrow(new RuntimeException("DB crash"));

        // verify no exception is thrown to caller, i.e. handles handleChatMessageReceived gracefully
        saveListener.handleChatMessageReceived(event);

        verify(chatMessageMapper).findByPnmId(1L, "pnm_001");
    }

    @Test
    @DisplayName("付款订单消息 - 保存订单状态与完整快照")
    void onEvent_paidOrder_persistsOrderSnapshot() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setPnmId("pnm_order");
        data.setSId("buyer@goofish");
        data.setSenderUserId("buyer-1@goofish");
        data.setSenderUserName("买家");
        data.setXyGoodsId("goods-1");
        data.setOrderId("order-1");
        data.setOrderStatus(2);
        data.setOrderStatusText("等待卖家发货");
        data.setOrderSnapshot("{\"orderId\":\"order-1\"}");
        data.setMessageTime(1_000L);
        when(chatMessageMapper.insert(any())).thenReturn(1);

        saveListener.handleChatMessageReceived(new ChatMessageReceivedEvent(this, data));

        ArgumentCaptor<XianyuOrder> order = ArgumentCaptor.forClass(XianyuOrder.class);
        verify(orderMapper).upsertFromMessage(order.capture());
        assertEquals("buyer-1", order.getValue().getBuyerUserId());
        assertEquals(2, order.getValue().getOrderStatus());
        assertEquals(1_000L, order.getValue().getOrderPayTime());
        assertEquals(
                "{\"orderId\":\"order-1\"}", order.getValue().getCompleteMsg());
    }

    @Test
    @DisplayName("空订单ID - 只保存聊天消息不创建订单")
    void onEvent_emptyOrder_doesNotPersistOrder() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setPnmId("pnm_no_order");
        when(chatMessageMapper.insert(any())).thenReturn(1);

        saveListener.handleChatMessageReceived(new ChatMessageReceivedEvent(this, data));

        verifyNoInteractions(orderMapper);
        verify(chatMessageMapper).insert(any());
    }
}
