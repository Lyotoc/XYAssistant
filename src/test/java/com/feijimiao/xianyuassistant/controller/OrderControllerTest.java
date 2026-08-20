package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.OrderDetailReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.OrderListReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.OrderListRespDTO;
import com.feijimiao.xianyuassistant.entity.XianyuGoodsOrder;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsOrderMapper;
import com.feijimiao.xianyuassistant.service.OrderService;
import com.feijimiao.xianyuassistant.service.PendingOrderPollService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@DisplayName("订单控制器单元测试")
class OrderControllerTest {

    private OrderController orderController;
    private OrderService orderService;
    private XianyuGoodsOrderMapper orderMapper;
    private PendingOrderPollService pendingOrderPollService;

    @BeforeEach
    void setUp() {
        orderController = new OrderController();
        orderService = mock(OrderService.class);
        orderMapper = mock(XianyuGoodsOrderMapper.class);
        pendingOrderPollService = mock(PendingOrderPollService.class);

        ReflectionTestUtils.setField(orderController, "orderService", orderService);
        ReflectionTestUtils.setField(orderController, "orderMapper", orderMapper);
        ReflectionTestUtils.setField(orderController, "pendingOrderPollService", pendingOrderPollService);
    }

    @Test
    @DisplayName("查询订单列表_分页_返回列表")
    void listOrders_returns() {
        OrderListReqDTO reqDTO = new OrderListReqDTO();
        reqDTO.setPageSize(10);
        reqDTO.setPageNum(1);

        when(orderMapper.countByCondition(any(), any(), any(), any())).thenReturn(1L);
        XianyuGoodsOrder order = new XianyuGoodsOrder();
        order.setId(100L);
        order.setOrderId("order_123");
        when(orderMapper.selectByConditionWithPage(any(), any(), any(), any(), eq(10), eq(0)))
                .thenReturn(List.of(order));

        ResultObject<OrderListRespDTO> result = orderController.listOrders(reqDTO);
        assertNotNull(result);
        assertEquals(200, result.getCode());
        assertEquals(1, result.getData().getTotal());
        assertEquals("order_123", result.getData().getRecords().get(0).getOrderId());
    }

    @Test
    @DisplayName("获取订单详情_返回结果")
    void getOrder_returns() {
        OrderDetailReqDTO reqDTO = new OrderDetailReqDTO();
        reqDTO.setXianyuAccountId(1L);
        reqDTO.setOrderId("order_123");
        reqDTO.setFromServer(true);

        when(orderService.getOrderDetail(1L, "order_123")).thenReturn("mock_detail_json");

        ResultObject<String> result = orderController.getOrderDetail(reqDTO);
        assertNotNull(result);
        assertEquals(200, result.getCode());
        assertEquals("mock_detail_json", result.getData());
    }

    @Test
    @DisplayName("凭证发货_调用服务")
    void deliverOrder_calls() {
        OrderController.ConsignDummyReqDTO reqDTO = new OrderController.ConsignDummyReqDTO();
        reqDTO.setXianyuAccountId(1L);
        reqDTO.setOrderId("order_123");
        reqDTO.setXyGoodsId("goods_123");

        when(orderService.consignDummyDeliveryWithConfig(1L, "goods_123", "order_123")).thenReturn("success");

        ResultObject<String> result = orderController.consignDummyDelivery(reqDTO);
        assertNotNull(result);
        assertEquals(200, result.getCode());
        assertEquals("success", result.getData());
    }
}
