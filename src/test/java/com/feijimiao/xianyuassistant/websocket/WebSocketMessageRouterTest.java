package com.feijimiao.xianyuassistant.websocket;

import com.feijimiao.xianyuassistant.service.WebSocketService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.springframework.test.util.ReflectionTestUtils;
import com.feijimiao.xianyuassistant.websocket.handler.AbstractLwpHandler;

import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.*;

class WebSocketMessageRouterTest {

    @Test
    void completesPendingResponseThroughServiceInterface() {
        WebSocketMessageRouter router = new WebSocketMessageRouter();
        WebSocketService webSocketService = mock(WebSocketService.class);
        ReflectionTestUtils.setField(router, "webSocketService", webSocketService);

        router.route("3", Map.of(
                "code", 200,
                "headers", Map.of("mid", "message-1")
        ));

        verify(webSocketService).completePendingResponse(3L, "message-1", 200);
    }

    @Test @DisplayName("LWP 路由调用已注册处理器")
    void lwpRoute_callsRegisteredHandler() {
        WebSocketMessageRouter router = router(); AbstractLwpHandler handler = mock(AbstractLwpHandler.class);
        when(handler.getLwpPath()).thenReturn("/test"); router.registerHandler(handler); Map<String, Object> message = Map.of("lwp", "/test");
        router.route("3", message); verify(handler).handle("3", message);
    }

    @Test @DisplayName("未知路由不分发到处理器")
    void unknownRoute_doesNotDispatch() {
        WebSocketMessageRouter router = router(); AbstractLwpHandler handler = mock(AbstractLwpHandler.class);
        when(handler.getLwpPath()).thenReturn("/known"); router.registerHandler(handler); router.route("3", Map.of("lwp", "/unknown"));
        verify(handler, never()).handle(anyString(), any());
    }

    @Test @DisplayName("响应码矩阵正确传递到服务")
    void responseCodeMatrix_dispatchesToCorrectCode() {
        WebSocketMessageRouter router = router(); WebSocketService service = (WebSocketService) ReflectionTestUtils.getField(router, "webSocketService");
        for (int code : new int[]{200, 401, 500, 418}) router.route("3", Map.of("code", code, "headers", Map.of("mid", "m" + code)));
        verify(service).completePendingResponse(3L, "m200", 200); verify(service).completePendingResponse(3L, "m401", 401);
        verify(service).completePendingResponse(3L, "m500", 500); verify(service).completePendingResponse(3L, "m418", 418);
    }

    @Test @DisplayName("处理器异常被隔离且后续消息仍可处理")
    void handlerException_isolated_otherHandlersStillFire() {
        WebSocketMessageRouter router = router(); AbstractLwpHandler broken = mock(AbstractLwpHandler.class); AbstractLwpHandler healthy = mock(AbstractLwpHandler.class);
        when(broken.getLwpPath()).thenReturn("/broken"); when(healthy.getLwpPath()).thenReturn("/healthy"); doThrow(new RuntimeException("boom")).when(broken).handle(anyString(), any());
        router.registerHandler(broken); router.registerHandler(healthy); router.route("3", Map.of("lwp", "/broken")); router.route("3", Map.of("lwp", "/healthy"));
        verify(healthy).handle("3", Map.of("lwp", "/healthy"));
    }

    private WebSocketMessageRouter router() {
        WebSocketMessageRouter router = new WebSocketMessageRouter(); ReflectionTestUtils.setField(router, "webSocketService", mock(WebSocketService.class)); return router;
    }
}
