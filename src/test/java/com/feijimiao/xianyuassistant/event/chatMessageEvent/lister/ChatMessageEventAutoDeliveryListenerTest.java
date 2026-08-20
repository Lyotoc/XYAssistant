package com.feijimiao.xianyuassistant.event.chatMessageEvent.lister;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.feijimiao.xianyuassistant.entity.XianyuGoodsConfig;
import com.feijimiao.xianyuassistant.entity.XianyuGoodsInfo;
import com.feijimiao.xianyuassistant.entity.XianyuGoodsOrder;
import com.feijimiao.xianyuassistant.event.chatMessageEvent.ChatMessageData;
import com.feijimiao.xianyuassistant.event.chatMessageEvent.ChatMessageReceivedEvent;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsConfigMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsInfoMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsOrderMapper;
import com.feijimiao.xianyuassistant.service.AutoDeliveryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("自动发货事件监听器测试")
class ChatMessageEventAutoDeliveryListenerTest {

    private ChatMessageEventAutoDeliveryListener listener;
    private XianyuGoodsOrderMapper orderMapper;
    private XianyuGoodsInfoMapper goodsInfoMapper;
    private XianyuGoodsConfigMapper goodsConfigMapper;
    private AutoDeliveryService autoDeliveryService;

    @BeforeEach
    void setUp() {
        listener = new ChatMessageEventAutoDeliveryListener();
        orderMapper = mock(XianyuGoodsOrderMapper.class);
        goodsInfoMapper = mock(XianyuGoodsInfoMapper.class);
        goodsConfigMapper = mock(XianyuGoodsConfigMapper.class);
        autoDeliveryService = mock(AutoDeliveryService.class);

        ReflectionTestUtils.setField(listener, "orderMapper", orderMapper);
        ReflectionTestUtils.setField(listener, "goodsInfoMapper", goodsInfoMapper);
        ReflectionTestUtils.setField(listener, "goodsConfigMapper", goodsConfigMapper);
        ReflectionTestUtils.setField(listener, "autoDeliveryService", autoDeliveryService);
    }

    @Test
    @DisplayName("非付款消息 - 跳过发货流程")
    void onEvent_nonPaymentMessage_skipped() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setContentType(1); // Normal chat message
        data.setMsgContent("想要这个商品");

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);
        listener.handleChatMessageReceived(event);

        verifyNoInteractions(goodsInfoMapper, goodsConfigMapper, orderMapper, autoDeliveryService);
    }

    @Test
    @DisplayName("付款消息但缺少商品ID/会话ID - 跳过发货流程")
    void onEvent_paymentMessage_missingItem_skipped() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setContentType(26);
        data.setMsgContent("[已付款，待发货]");
        data.setXyGoodsId(null); // Missing goods ID
        data.setSId("session_001");

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);
        listener.handleChatMessageReceived(event);

        verifyNoInteractions(goodsInfoMapper, goodsConfigMapper, orderMapper, autoDeliveryService);
    }

    @Test
    @DisplayName("付款消息但未找到对应的商品信息 - 跳过发货流程")
    void onEvent_paymentMessage_itemNotFound_skipped() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setContentType(26);
        data.setMsgContent("[已付款，待发货]");
        data.setXyGoodsId("xy_001");
        data.setSId("session_001");

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);

        when(goodsInfoMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);

        listener.handleChatMessageReceived(event);

        verify(goodsInfoMapper).selectOne(any(QueryWrapper.class));
        verifyNoInteractions(goodsConfigMapper, orderMapper, autoDeliveryService);
    }

    @Test
    @DisplayName("付款消息但商品未开启自动发货开关 - 跳过发货流程")
    void onEvent_paymentMessage_featureDisabled_skipped() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setContentType(26);
        data.setMsgContent("[已付款，待发货]");
        data.setXyGoodsId("xy_001");
        data.setSId("session_001");

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);

        XianyuGoodsInfo goodsInfo = new XianyuGoodsInfo();
        goodsInfo.setId(100L);
        when(goodsInfoMapper.selectOne(any(QueryWrapper.class))).thenReturn(goodsInfo);

        XianyuGoodsConfig goodsConfig = new XianyuGoodsConfig();
        goodsConfig.setXianyuAutoDeliveryOn(0); // Disabled
        when(goodsConfigMapper.selectByAccountAndGoodsId(1L, "xy_001")).thenReturn(goodsConfig);

        listener.handleChatMessageReceived(event);

        verify(goodsInfoMapper).selectOne(any(QueryWrapper.class));
        verify(goodsConfigMapper).selectByAccountAndGoodsId(1L, "xy_001");
        verifyNoInteractions(orderMapper, autoDeliveryService);
    }

    @Test
    @DisplayName("合法的付款消息 - 成功创建订单并触发自动发货")
    void onEvent_paymentMessage_succeeds_createsOrder() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setContentType(26);
        data.setMsgContent("[已付款，待发货]");
        data.setXyGoodsId("xy_001");
        data.setSId("session_001");
        data.setOrderId("order_123");
        data.setSenderUserName("buyer_tom");

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);

        XianyuGoodsInfo goodsInfo = new XianyuGoodsInfo();
        goodsInfo.setId(100L);
        when(goodsInfoMapper.selectOne(any(QueryWrapper.class))).thenReturn(goodsInfo);

        XianyuGoodsConfig goodsConfig = new XianyuGoodsConfig();
        goodsConfig.setXianyuAutoDeliveryOn(1); // Enabled
        when(goodsConfigMapper.selectByAccountAndGoodsId(1L, "xy_001")).thenReturn(goodsConfig);

        doAnswer(invocation -> {
            XianyuGoodsOrder order = invocation.getArgument(0);
            order.setId(888L);
            return 1;
        }).when(orderMapper).insert(any(XianyuGoodsOrder.class));

        listener.handleChatMessageReceived(event);

        verify(orderMapper).insert(any(XianyuGoodsOrder.class));
        verify(autoDeliveryService).executeDelivery(
                eq(888L), eq(1L), eq("xy_001"), eq("session_001"),
                eq("order_123"), eq("buyer_tom"), eq(true)
        );
    }

    @Test
    @DisplayName("唯一约束冲突（订单已存在） - 捕获冲突并跳过发货")
    void onEvent_paymentMessage_duplicateUniqueKey_dedupes() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setContentType(26);
        data.setMsgContent("[已付款，待发货]");
        data.setXyGoodsId("xy_001");
        data.setSId("session_001");

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);

        XianyuGoodsInfo goodsInfo = new XianyuGoodsInfo();
        goodsInfo.setId(100L);
        when(goodsInfoMapper.selectOne(any(QueryWrapper.class))).thenReturn(goodsInfo);

        XianyuGoodsConfig goodsConfig = new XianyuGoodsConfig();
        goodsConfig.setXianyuAutoDeliveryOn(1); // Enabled
        when(goodsConfigMapper.selectByAccountAndGoodsId(1L, "xy_001")).thenReturn(goodsConfig);

        when(orderMapper.insert(any(XianyuGoodsOrder.class))).thenThrow(new RuntimeException("UNIQUE constraint failed"));

        listener.handleChatMessageReceived(event);

        verify(orderMapper).insert(any(XianyuGoodsOrder.class));
        verifyNoInteractions(autoDeliveryService);
    }
}
