package com.feijimiao.xianyuassistant.utils;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("闲鱼API版本URL测试")
class XianyuApiUtilsTest {

    @Test
    @DisplayName("旧调用继续默认使用1.0")
    void defaultVersion_remainsOnePointZero() {
        Map<String, String> params = XianyuApiUtils.buildStandardParams("legacy.api", "1", "sign");
        String url = ReflectionTestUtils.invokeMethod(XianyuApiUtils.class, "buildUrl", "legacy.api", params);

        assertEquals("1.0", params.get("v"));
        assertTrue(url.startsWith("https://h5api.m.goofish.com/h5/legacy.api/1.0/?"));
    }

    @Test
    @DisplayName("显式版本同时写入v参数和endpoint路径")
    void explicitVersion_updatesQueryAndPath() {
        Map<String, String> params = XianyuApiUtils.buildStandardParams("versioned.api", "2.0", "1", "sign");
        String url = ReflectionTestUtils.invokeMethod(
                XianyuApiUtils.class, "buildUrl", "versioned.api", "2.0", Map.of());

        assertEquals("2.0", params.get("v"));
        assertEquals("https://h5api.m.goofish.com/h5/versioned.api/2.0/", url);
    }
}
