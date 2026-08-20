package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.service.RiskControlService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("风控服务单元测试")
class RiskControlServiceImplTest {

    private RiskControlServiceImpl riskControlService;

    private static final String RISK_CONTROL_ERROR = "RGV587_ERROR";
    private static final String RATE_LIMIT_ERROR = "被挤爆啦";
    private static final String TOKEN_EXPIRED_ERROR = "TOKEN_EXPIRED";

    @BeforeEach
    void setUp() {
        riskControlService = new RiskControlServiceImpl();
    }

    @Test
    @DisplayName("检测验证码_输入匹配_返回真")
    void detectCaptcha_inputMatch_returnsTrue() {
        Map<String, Object> response = new HashMap<>();
        response.put("ret", List.of("FAIL::" + RISK_CONTROL_ERROR));
        assertTrue(riskControlService.detectRiskControl(response));

        response.put("ret", List.of("FAIL::" + RATE_LIMIT_ERROR));
        assertTrue(riskControlService.detectRiskControl(response));
    }

    @Test
    @DisplayName("检测验证码_不匹配_返回假")
    void detectCaptcha_noMatch_returnsFalse() {
        Map<String, Object> response = new HashMap<>();
        response.put("ret", List.of("SUCCESS::调用成功"));
        assertFalse(riskControlService.detectRiskControl(response));

        response.put("ret", List.of("FAIL::OTHER_ERROR"));
        assertFalse(riskControlService.detectRiskControl(response));

        assertFalse(riskControlService.detectRiskControl(null));
    }

    @Test
    @DisplayName("检测Token过期_无效Cookie_返回真")
    void detectTokenExpired_invalidCookie_returnsTrue() {
        Map<String, Object> response = new HashMap<>();
        response.put("code", 401);
        assertTrue(riskControlService.isTokenExpired(response));

        Map<String, Object> response2 = new HashMap<>();
        response2.put("ret", List.of("FAIL::" + TOKEN_EXPIRED_ERROR));
        assertTrue(riskControlService.isTokenExpired(response2));

        Map<String, Object> response3 = new HashMap<>();
        response3.put("ret", List.of("FAIL::登录过期"));
        assertTrue(riskControlService.isTokenExpired(response3));
    }

    @Test
    @DisplayName("检测Token过期_有效Cookie_返回假")
    void detectTokenExpired_validCookie_returnsFalse() {
        Map<String, Object> response = new HashMap<>();
        response.put("code", 200);
        response.put("ret", List.of("SUCCESS::调用成功"));
        assertFalse(riskControlService.isTokenExpired(response));

        assertFalse(riskControlService.isTokenExpired(null));
    }

    @Test
    @DisplayName("处理一般错误_已记录并返回")
    void handleGeneralError_loggedAndReturned() {
        Map<String, Object> response = new HashMap<>();
        response.put("code", 200);
        response.put("ret", List.of("SUCCESS::调用成功"));
        assertEquals(RiskControlService.RiskControlResult.NORMAL, riskControlService.handleRiskControl(1L, response));

        Map<String, Object> responseExpired = new HashMap<>();
        responseExpired.put("code", 401);
        assertEquals(RiskControlService.RiskControlResult.TOKEN_EXPIRED, riskControlService.handleRiskControl(1L, responseExpired));

        Map<String, Object> responseRisk = new HashMap<>();
        responseRisk.put("ret", List.of("FAIL::" + RISK_CONTROL_ERROR));
        assertEquals(RiskControlService.RiskControlResult.RISK_CONTROL_DETECTED, riskControlService.handleRiskControl(1L, responseRisk));

        Map<String, Object> responseRate = new HashMap<>();
        responseRate.put("ret", List.of("FAIL::" + RATE_LIMIT_ERROR));
        assertEquals(RiskControlService.RiskControlResult.RATE_LIMITED, riskControlService.handleRiskControl(1L, responseRate));

        assertEquals(RiskControlService.RiskControlResult.NORMAL, riskControlService.handleRiskControl(1L, null));
    }
}
