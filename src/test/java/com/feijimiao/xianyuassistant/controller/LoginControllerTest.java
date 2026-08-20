package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.controller.dto.LoginReqDTO;
import com.feijimiao.xianyuassistant.service.AuthService;
import com.feijimiao.xianyuassistant.service.bo.*;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LoginControllerTest {
    private LoginController controller; private AuthService service;
    @BeforeEach void setUp() { controller = new LoginController(); service = mock(AuthService.class); ReflectionTestUtils.setField(controller, "authService", service); }
    @Test @DisplayName("检查用户存在时返回存在标记") void checkUserExists_returnsFlag() {
        CheckUserExistsRespBO bo = new CheckUserExistsRespBO(); bo.setExists(true); when(service.checkUserExists()).thenReturn(bo);
        assertTrue(controller.checkUserExists().getData().getExists());
    }
    @Test @DisplayName("合法账号密码登录返回令牌") void login_validCredentials_returnsToken() {
        LoginReqDTO req = new LoginReqDTO(); req.setUsername("tester"); req.setPassword("secret1"); HttpServletRequest http = mock(HttpServletRequest.class);
        when(http.getRemoteAddr()).thenReturn("127.0.0.1"); when(service.checkLoginAttempt("127.0.0.1")).thenReturn(true);
        LoginRespBO bo = new LoginRespBO(); bo.setToken("token-1"); bo.setUsername("tester"); when(service.login(any())).thenReturn(bo);
        assertEquals("token-1", controller.login(req, http).getData().getToken()); verify(service).clearLoginFailure("127.0.0.1");
    }
}
