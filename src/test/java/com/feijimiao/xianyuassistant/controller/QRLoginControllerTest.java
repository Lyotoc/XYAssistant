package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.controller.dto.*;
import com.feijimiao.xianyuassistant.service.QRLoginService;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class QRLoginControllerTest {
    private QRLoginController controller; private QRLoginService service;
    @BeforeEach void setUp() { controller = new QRLoginController(); service = mock(QRLoginService.class); ReflectionTestUtils.setField(controller, "qrLoginService", service); }
    @Test @DisplayName("生成二维码返回会话信息") void generateQRCode_returnsSession() {
        QRLoginResponse response = new QRLoginResponse(true, "s1", "https://qr", "ok"); when(service.generateQRCode()).thenReturn(response);
        assertSame(response, controller.generateQRCode().getData());
    }
    @Test @DisplayName("查询二维码会话返回当前状态") void getSessionStatus_returnsStatus() {
        QRStatusResponse response = new QRStatusResponse(); response.setStatus("CONFIRMED"); when(service.getSessionStatus("s1")).thenReturn(response);
        assertSame(response, controller.getSessionStatus("s1").getData());
    }
}
