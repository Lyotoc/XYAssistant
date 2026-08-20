package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.*;
import com.feijimiao.xianyuassistant.service.AutoDeliveryService;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AutoDeliveryControllerTest {
    private AutoDeliveryController controller; private AutoDeliveryService service;
    @BeforeEach void setUp() { controller = new AutoDeliveryController(); service = mock(AutoDeliveryService.class); ReflectionTestUtils.setField(controller, "autoDeliveryService", service); }
    @Test @DisplayName("触发自动发货透传服务结果") void triggerAutoDelivery_returnsServiceResult() {
        TriggerAutoDeliveryReqDTO req = new TriggerAutoDeliveryReqDTO(); ResultObject<String> expected = ResultObject.success("sent"); when(service.triggerAutoDelivery(req)).thenReturn(expected);
        assertSame(expected, controller.triggerAutoDelivery(req));
    }
    @Test @DisplayName("手动发货传递账号订单与内容") void manualDelivery_returnsServiceResult() {
        ManualDeliveryReqDTO req = new ManualDeliveryReqDTO(); req.setXianyuAccountId(1L); req.setOrderId("o1"); req.setContent("code"); when(service.manualDelivery(1L,"o1","code")).thenReturn(ResultObject.success("ok"));
        assertEquals("ok", controller.manualDelivery(req).getData());
    }
}
