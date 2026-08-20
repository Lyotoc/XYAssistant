package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("WebSocket控制器单元测试")
class WebSocketControllerTest {

    private WebSocketController webSocketController;
    private WebSocketService webSocketService;
    private ApplicationContext applicationContext;
    private TokenRefreshService tokenRefreshService;
    private CookieRefreshService cookieRefreshService;
    private SentMessageSaveService sentMessageSaveService;
    private AutoReplyDelayService autoReplyDelayService;
    private OperationLogService operationLogService;

    @BeforeEach
    void setUp() {
        webSocketController = new WebSocketController();
        webSocketService = mock(WebSocketService.class);
        applicationContext = mock(ApplicationContext.class);
        tokenRefreshService = mock(TokenRefreshService.class);
        cookieRefreshService = mock(CookieRefreshService.class);
        sentMessageSaveService = mock(SentMessageSaveService.class);
        autoReplyDelayService = mock(AutoReplyDelayService.class);
        operationLogService = mock(OperationLogService.class);

        ReflectionTestUtils.setField(webSocketController, "webSocketService", webSocketService);
        ReflectionTestUtils.setField(webSocketController, "applicationContext", applicationContext);
        ReflectionTestUtils.setField(webSocketController, "tokenRefreshService", tokenRefreshService);
        ReflectionTestUtils.setField(webSocketController, "cookieRefreshService", cookieRefreshService);
        ReflectionTestUtils.setField(webSocketController, "sentMessageSaveService", sentMessageSaveService);
        ReflectionTestUtils.setField(webSocketController, "autoReplyDelayService", autoReplyDelayService);
        ReflectionTestUtils.setField(webSocketController, "operationLogService", operationLogService);
    }

    @Test
    @DisplayName("发送消息_合法参数_成功")
    void sendMessage_valid_succeeds() {
        WebSocketController.SendMessageReqDTO reqDTO = new WebSocketController.SendMessageReqDTO();
        reqDTO.setXianyuAccountId(1L);
        reqDTO.setCid("cid_123");
        reqDTO.setToId("to_123");
        reqDTO.setText("hello");

        when(webSocketService.isConnected(1L)).thenReturn(true);
        when(webSocketService.sendMessage(1L, "cid_123", "to_123", "hello")).thenReturn(true);

        ResultObject<String> result = webSocketController.sendMessage(reqDTO);
        assertNotNull(result);
        assertEquals(200, result.getCode());
        assertEquals("消息发送成功", result.getData());
        verify(sentMessageSaveService).saveManualReply(1L, "cid_123", "to_123", "hello", null);
    }

    @Test
    @DisplayName("启动连接_返回连接会话")
    void connect_returnsSession() {
        WebSocketController.StartWebSocketReqDTO reqDTO = new WebSocketController.StartWebSocketReqDTO();
        reqDTO.setXianyuAccountId(1L);
        reqDTO.setAccessToken("token_123");

        when(webSocketService.startWebSocketWithToken(1L, "token_123")).thenReturn(true);

        ResultObject<WebSocketController.CaptchaInfoDTO> result = webSocketController.startWebSocket(reqDTO);
        assertNotNull(result);
        assertEquals(200, result.getCode());
        assertEquals("WebSocket连接已启动", result.getMsg());
    }
}
