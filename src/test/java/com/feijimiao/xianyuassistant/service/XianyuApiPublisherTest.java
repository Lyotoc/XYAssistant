package com.feijimiao.xianyuassistant.service;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class XianyuApiPublisherTest {

    @Test
    void detectsKnownCaptchaResponses() {
        XianyuApiPublisher publisher = new XianyuApiPublisher();
        assertTrue(Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(
                publisher, "looksLikeCaptcha", "FAIL_SYS_USER_VALIDATE", "https://h5api.m.goofish.com")));
        assertTrue(Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(
                publisher, "looksLikeCaptcha", "", "https://example.com/_____tmd_____/page")));
        assertFalse(Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(
                publisher, "looksLikeCaptcha", "{\"ret\":[\"SUCCESS::调用成功\"]}", "https://h5api.m.goofish.com")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void buildsCartesianSkuCombinationsWithNumericQuantity() {
        XianyuApiPublisher publisher = new XianyuApiPublisher();
        List<Map<String, Object>> groups = List.of(Map.of("name", "颜色"), Map.of("name", "尺码"));
        List<List<String>> values = List.of(List.of("黑", "白"), List.of("M", "L"));
        List<Map<String, Object>> output = new ArrayList<>();

        ReflectionTestUtils.invokeMethod(publisher, "buildSkuCartesian",
                groups, values, 0, new ArrayList<Map<String, String>>(), output, "1200");

        assertEquals(4, output.size());
        assertEquals(1, output.get(0).get("quantity"));
        assertEquals("1200", output.get(0).get("priceInCent"));
        assertEquals(2, ((List<Map<String, String>>) output.get(0).get("propertyList")).size());
    }
}
