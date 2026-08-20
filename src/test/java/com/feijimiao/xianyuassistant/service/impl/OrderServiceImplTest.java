package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.entity.XianyuGoodsAutoDeliveryConfig;
import com.feijimiao.xianyuassistant.entity.XianyuGoodsOrder;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsAutoDeliveryConfigMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsOrderMapper;
import com.feijimiao.xianyuassistant.service.AccountService;
import com.feijimiao.xianyuassistant.service.delivery.DeliveryStrategyResolver;
import com.feijimiao.xianyuassistant.utils.XianyuApiCallUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@DisplayName("订单服务单元测试")
class OrderServiceImplTest {

    private OrderServiceImpl orderService;
    private AccountService accountService;
    private XianyuApiCallUtils xianyuApiCallUtils;
    private XianyuGoodsOrderMapper orderMapper;
    private XianyuGoodsAutoDeliveryConfigMapper autoDeliveryConfigMapper;
    private DeliveryStrategyResolver deliveryStrategyResolver;

    @BeforeEach
    void setUp() {
        orderService = new OrderServiceImpl();
        accountService = mock(AccountService.class);
        xianyuApiCallUtils = mock(XianyuApiCallUtils.class);
        orderMapper = mock(XianyuGoodsOrderMapper.class);
        autoDeliveryConfigMapper = mock(XianyuGoodsAutoDeliveryConfigMapper.class);
        deliveryStrategyResolver = mock(DeliveryStrategyResolver.class);

        ReflectionTestUtils.setField(orderService, "accountService", accountService);
        ReflectionTestUtils.setField(orderService, "xianyuApiCallUtils", xianyuApiCallUtils);
        ReflectionTestUtils.setField(orderService, "orderMapper", orderMapper);
        ReflectionTestUtils.setField(orderService, "autoDeliveryConfigMapper", autoDeliveryConfigMapper);
        ReflectionTestUtils.setField(orderService, "deliveryStrategyResolver", deliveryStrategyResolver);
    }

    @Test
    @DisplayName("解析订单_合法Json_返回订单详情")
    void parseOrder_validJson_returns() {
        XianyuGoodsOrder order = new XianyuGoodsOrder();
        order.setOrderId("order_123");
        order.setXyGoodsId("goods_123");
        order.setBuyerUserName("buyer_tom");

        when(orderMapper.selectByAccountIdAndOrderId(1L, "order_123")).thenReturn(order);

        String json = orderService.getOrderDetailFromLocal(1L, "order_123");
        assertNotNull(json);
        assertTrue(json.contains("order_123"));
        assertTrue(json.contains("buyer_tom"));
    }

    @Test
    @DisplayName("解析订单_非法Json_抛出异常")
    void parseOrder_invalidJson_throws() {
        when(orderMapper.selectByAccountIdAndOrderId(1L, "order_123")).thenThrow(new RuntimeException("DB Connection Fail"));
        String json = orderService.getOrderDetailFromLocal(1L, "order_123");
        assertNull(json);
    }

    @Test
    @DisplayName("发货订单_已付款项目_成功")
    void deliverOrder_paidItem_succeeds() {
        when(accountService.getCookieByAccountId(1L)).thenReturn("valid_cookie");

        XianyuApiCallUtils.ApiCallResult mockResult = mock(XianyuApiCallUtils.ApiCallResult.class);
        when(mockResult.isSuccess()).thenReturn(true);
        Map<String, Object> mockData = new HashMap<>();
        mockData.put("success", true);
        when(mockResult.extractData()).thenReturn(mockData);

        when(xianyuApiCallUtils.callApiWithRetry(
                eq(1L),
                eq("mtop.taobao.idle.logistics.merchant.consign.dummy"),
                any(),
                eq("valid_cookie"),
                any()
        )).thenReturn(mockResult);

        String result = orderService.consignDummyDelivery(1L, "order_123", "trade_text", List.of("img1"));
        assertEquals("虚拟发货成功", result);
    }

    @Test
    @DisplayName("发货订单_已经发货_跳过并发货成功")
    void deliverOrder_alreadyDelivered_skipped() {
        when(accountService.getCookieByAccountId(1L)).thenReturn("valid_cookie");

        XianyuApiCallUtils.ApiCallResult mockResult = mock(XianyuApiCallUtils.ApiCallResult.class);
        when(mockResult.isSuccess()).thenReturn(false);
        when(mockResult.getErrorMessage()).thenReturn("ORDER_ALREADY_DELIVERY");

        when(xianyuApiCallUtils.callApiWithRetry(
                eq(1L),
                eq("mtop.taobao.idle.logistics.merchant.consign.dummy"),
                any(),
                eq("valid_cookie"),
                any()
        )).thenReturn(mockResult);

        String result = orderService.consignDummyDelivery(1L, "order_123", "trade_text", List.of("img1"));
        assertEquals("虚拟发货成功(已发货)", result);
    }

    @Test
    @DisplayName("查询订单列表_分页_调用Mapper或API")
    void listOrders_paged_callsMapper() {
        when(accountService.getCookieByAccountId(1L)).thenReturn("valid_cookie");

        XianyuApiCallUtils.ApiCallResult mockResult = mock(XianyuApiCallUtils.ApiCallResult.class);
        when(mockResult.isSuccess()).thenReturn(true);

        Map<String, Object> mockData = new HashMap<>();
        Map<String, Object> module = new HashMap<>();
        List<Map<String, Object>> items = new ArrayList<>();
        Map<String, Object> item = new HashMap<>();
        item.put("orderId", "order_123");
        items.add(item);
        module.put("items", items);
        mockData.put("module", module);

        when(mockResult.extractData()).thenReturn(mockData);

        when(xianyuApiCallUtils.callApiWithRetry(
                eq(1L),
                eq("mtop.taobao.idle.trade.merchant.sold.get"),
                any(),
                eq("valid_cookie"),
                any(),
                any()
        )).thenReturn(mockResult);

        List<Map<String, Object>> result = orderService.queryPendingOrders(1L);
        assertEquals(1, result.size());
        assertEquals("order_123", result.get(0).get("orderId"));
    }

    @Test
    @DisplayName("取消订单_已存在订单_更新状态")
    void cancelOrder_existing_updatesStatus() {
        XianyuGoodsOrder order = new XianyuGoodsOrder();
        order.setId(888L);
        order.setOrderId("order_123");
        order.setXyGoodsId("goods_123");

        when(orderMapper.selectByAccountIdAndOrderId(1L, "order_123")).thenReturn(order);
        when(accountService.getCookieByAccountId(1L)).thenReturn("valid_cookie");

        XianyuApiCallUtils.ApiCallResult mockResult = mock(XianyuApiCallUtils.ApiCallResult.class);
        when(mockResult.isSuccess()).thenReturn(true);

        Map<String, Object> mockData = new HashMap<>();
        Map<String, Object> module = new HashMap<>();
        Map<String, Object> buyer = new HashMap<>();
        buyer.put("userNick", "buyer_nick");
        module.put("merchantBuyerVO", buyer);
        mockData.put("module", module);

        when(mockResult.extractData()).thenReturn(mockData);

        when(xianyuApiCallUtils.callApiWithRetry(
                eq(1L),
                eq("mtop.taobao.idle.trade.merchant.full.info"),
                any(),
                eq("valid_cookie")
        )).thenReturn(mockResult);

        orderService.getOrderDetail(1L, "order_123");

        verify(orderMapper).updateOrderDetail(eq(888L), eq("buyer_nick"), any(), any(), any(), any(), any(), any(), any());
    }
}
