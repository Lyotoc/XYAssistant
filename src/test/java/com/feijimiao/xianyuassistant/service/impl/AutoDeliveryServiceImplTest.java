package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.entity.XianyuGoodsAutoDeliveryConfig;
import com.feijimiao.xianyuassistant.entity.XianyuGoodsConfig;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsAutoDeliveryConfigMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsConfigMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsOrderMapper;
import com.feijimiao.xianyuassistant.service.NotificationService;
import com.feijimiao.xianyuassistant.service.OrderService;
import com.feijimiao.xianyuassistant.service.SentMessageSaveService;
import com.feijimiao.xianyuassistant.service.WebSocketService;
import com.feijimiao.xianyuassistant.service.delivery.DeliveryContext;
import com.feijimiao.xianyuassistant.service.delivery.DeliveryStrategyResolver;
import com.feijimiao.xianyuassistant.service.delivery.OrderDetailFetcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("自动发货服务单元测试")
class AutoDeliveryServiceImplTest {

    private AutoDeliveryServiceImpl autoDeliveryService;
    private XianyuGoodsConfigMapper goodsConfigMapper;
    private XianyuGoodsAutoDeliveryConfigMapper autoDeliveryConfigMapper;
    private XianyuGoodsOrderMapper orderMapper;
    private WebSocketService webSocketService;
    private SentMessageSaveService sentMessageSaveService;
    private NotificationService notificationService;
    private OrderService orderService;
    private OrderDetailFetcher orderDetailFetcher;
    private DeliveryStrategyResolver deliveryStrategyResolver;

    @BeforeEach
    void setUp() {
        autoDeliveryService = new AutoDeliveryServiceImpl();
        goodsConfigMapper = mock(XianyuGoodsConfigMapper.class);
        autoDeliveryConfigMapper = mock(XianyuGoodsAutoDeliveryConfigMapper.class);
        orderMapper = mock(XianyuGoodsOrderMapper.class);
        webSocketService = mock(WebSocketService.class);
        sentMessageSaveService = mock(SentMessageSaveService.class);
        notificationService = mock(NotificationService.class);
        orderService = mock(OrderService.class);
        orderDetailFetcher = mock(OrderDetailFetcher.class);
        deliveryStrategyResolver = mock(DeliveryStrategyResolver.class);

        ReflectionTestUtils.setField(autoDeliveryService, "goodsConfigMapper", goodsConfigMapper);
        ReflectionTestUtils.setField(autoDeliveryService, "autoDeliveryConfigMapper", autoDeliveryConfigMapper);
        ReflectionTestUtils.setField(autoDeliveryService, "orderMapper", orderMapper);
        ReflectionTestUtils.setField(autoDeliveryService, "webSocketService", webSocketService);
        ReflectionTestUtils.setField(autoDeliveryService, "sentMessageSaveService", sentMessageSaveService);
        ReflectionTestUtils.setField(autoDeliveryService, "notificationService", notificationService);
        ReflectionTestUtils.setField(autoDeliveryService, "orderService", orderService);
        ReflectionTestUtils.setField(autoDeliveryService, "orderDetailFetcher", orderDetailFetcher);
        ReflectionTestUtils.setField(autoDeliveryService, "deliveryStrategyResolver", deliveryStrategyResolver);
    }

    @Test
    @DisplayName("发货普通商品 - 发货内容合法且发送成功")
    void executeDelivery_validItem_returnsSuccess() {
        XianyuGoodsConfig goodsConfig = new XianyuGoodsConfig();
        goodsConfig.setXianyuAutoDeliveryOn(1);
        when(goodsConfigMapper.selectByAccountAndGoodsId(1L, "xy_001")).thenReturn(goodsConfig);

        OrderDetailFetcher.OrderDetailInfo orderDetail = new OrderDetailFetcher.OrderDetailInfo();
        orderDetail.buyerUserName = "buyer_tom";
        orderDetail.skuId = "sku_111";
        orderDetail.buyNum = 1;
        when(orderDetailFetcher.fetch(1L, "xy_001", "order_123")).thenReturn(orderDetail);

        XianyuGoodsAutoDeliveryConfig deliveryConfig = new XianyuGoodsAutoDeliveryConfig();
        deliveryConfig.setDeliveryMode(1); // Text mode
        when(autoDeliveryConfigMapper.findByAccountIdAndGoodsIdAndSkuId(1L, "xy_001", "sku_111")).thenReturn(deliveryConfig);

        when(webSocketService.isConnected(1L)).thenReturn(true);
        when(deliveryStrategyResolver.resolve(eq(1), any(DeliveryContext.class))).thenReturn("Here is your product key");
        when(webSocketService.sendMessage(1L, "session_001", "session_001", "Here is your product key")).thenReturn(true);

        autoDeliveryService.executeDelivery(888L, 1L, "xy_001", "session_001@goofish", "order_123", "buyer_tom", false);

        verify(orderMapper).updateOrderDetail(eq(888L), any(), any(), any(), any(), any(), any(), any(), any());
        verify(webSocketService).sendMessage(1L, "session_001", "session_001", "Here is your product key");
        verify(orderMapper).updateStateContentAndFailReason(888L, 1, "Here is your product key", null);
        verify(sentMessageSaveService).saveAiAssistantReply(1L, "session_001", "session_001", "Here is your product key", "xy_001");
    }

    @Test
    @DisplayName("发货卡密商品但库存不足 - 标记发货失败")
    void executeDelivery_outOfStock_returnsFailed() {
        XianyuGoodsConfig goodsConfig = new XianyuGoodsConfig();
        goodsConfig.setXianyuAutoDeliveryOn(1);
        when(goodsConfigMapper.selectByAccountAndGoodsId(1L, "xy_001")).thenReturn(goodsConfig);

        OrderDetailFetcher.OrderDetailInfo orderDetail = new OrderDetailFetcher.OrderDetailInfo();
        orderDetail.skuId = "sku_222";
        orderDetail.buyNum = 1;
        when(orderDetailFetcher.fetch(1L, "xy_001", "order_123")).thenReturn(orderDetail);

        XianyuGoodsAutoDeliveryConfig deliveryConfig = new XianyuGoodsAutoDeliveryConfig();
        deliveryConfig.setDeliveryMode(2); // Card mode
        when(autoDeliveryConfigMapper.findByAccountIdAndGoodsIdAndSkuId(1L, "xy_001", "sku_222")).thenReturn(deliveryConfig);

        when(webSocketService.isConnected(1L)).thenReturn(true);
        // Returns null to simulate out of stock card keys
        when(deliveryStrategyResolver.resolve(eq(2), any(DeliveryContext.class))).thenReturn(null);

        autoDeliveryService.executeDelivery(888L, 1L, "xy_001", "session_001@goofish", "order_123", "buyer_tom", false);

        verify(orderMapper).updateStateContentAndFailReason(888L, -1, null, "卡密库存不足，无可用卡密");
        verify(notificationService).emitEvent(eq("delivery_fail"), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("发货卡密商品成功 - 获取卡密并发送成功")
    void executeDelivery_sendsCard_succeeds() {
        XianyuGoodsConfig goodsConfig = new XianyuGoodsConfig();
        goodsConfig.setXianyuAutoDeliveryOn(1);
        when(goodsConfigMapper.selectByAccountAndGoodsId(1L, "xy_001")).thenReturn(goodsConfig);

        OrderDetailFetcher.OrderDetailInfo orderDetail = new OrderDetailFetcher.OrderDetailInfo();
        orderDetail.skuId = "sku_222";
        orderDetail.buyNum = 1;
        when(orderDetailFetcher.fetch(1L, "xy_001", "order_123")).thenReturn(orderDetail);

        XianyuGoodsAutoDeliveryConfig deliveryConfig = new XianyuGoodsAutoDeliveryConfig();
        deliveryConfig.setDeliveryMode(2); // Card mode
        when(autoDeliveryConfigMapper.findByAccountIdAndGoodsIdAndSkuId(1L, "xy_001", "sku_222")).thenReturn(deliveryConfig);

        when(webSocketService.isConnected(1L)).thenReturn(true);
        when(deliveryStrategyResolver.resolve(eq(2), any(DeliveryContext.class))).thenReturn("CARD_CODE_XYZ123");
        when(webSocketService.sendMessage(1L, "session_001", "session_001", "CARD_CODE_XYZ123")).thenReturn(true);

        autoDeliveryService.executeDelivery(888L, 1L, "xy_001", "session_001@goofish", "order_123", "buyer_tom", false);

        verify(webSocketService).sendMessage(1L, "session_001", "session_001", "CARD_CODE_XYZ123");
        verify(orderMapper).updateStateContentAndFailReason(888L, 1, "CARD_CODE_XYZ123", null);
    }

    @Test
    @DisplayName("发货因WS断开尝试消息发送失败 - 正确持久化错误状态")
    void executeDelivery_statusUpdatePersists() {
        XianyuGoodsConfig goodsConfig = new XianyuGoodsConfig();
        goodsConfig.setXianyuAutoDeliveryOn(1);
        when(goodsConfigMapper.selectByAccountAndGoodsId(1L, "xy_001")).thenReturn(goodsConfig);

        OrderDetailFetcher.OrderDetailInfo orderDetail = new OrderDetailFetcher.OrderDetailInfo();
        orderDetail.skuId = "sku_111";
        orderDetail.buyNum = 1;
        when(orderDetailFetcher.fetch(1L, "xy_001", "order_123")).thenReturn(orderDetail);

        XianyuGoodsAutoDeliveryConfig deliveryConfig = new XianyuGoodsAutoDeliveryConfig();
        deliveryConfig.setDeliveryMode(1);
        when(autoDeliveryConfigMapper.findByAccountIdAndGoodsIdAndSkuId(1L, "xy_001", "sku_111")).thenReturn(deliveryConfig);

        when(webSocketService.isConnected(1L)).thenReturn(true);
        when(deliveryStrategyResolver.resolve(eq(1), any(DeliveryContext.class))).thenReturn("Dummy Text");
        // WebSocket sendMessage fails
        when(webSocketService.sendMessage(1L, "session_001", "session_001", "Dummy Text")).thenReturn(false);

        autoDeliveryService.executeDelivery(888L, 1L, "xy_001", "session_001@goofish", "order_123", "buyer_tom", false);

        verify(orderMapper).updateStateContentAndFailReason(888L, -1, "Dummy Text", "消息发送失败");
        verify(notificationService).emitEvent(eq("delivery_fail"), anyString(), anyString(), anyString());
    }
}
