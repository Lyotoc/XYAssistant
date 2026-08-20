package com.feijimiao.xianyuassistant.utils;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CookieUtilsTest {
    @Test
    @DisplayName("Cookie 格式化后再解析保留全部属性")
    void CookieUtils_roundTrip_preservesAllAttributes() {
        Map<String, String> source = new LinkedHashMap<>();
        source.put("_m_h5_tk", "token_123");
        source.put("unb", "9988");
        source.put("track", "hello world");
        assertEquals(source, CookieUtils.parseCookies(CookieUtils.formatCookies(source)));
    }

    @Test
    @DisplayName("Cookie 值中的等号不会被错误截断")
    void CookieUtils_handlesEqualsInValue() {
        assertEquals("abc=def==", CookieUtils.parseCookies("token=abc=def==; uid=1").get("token"));
    }

    @Test
    @DisplayName("空 Cookie 输入按契约过滤为空结果")
    void CookieUtils_expiryFilter_correct() {
        assertTrue(CookieUtils.parseCookies(null).isEmpty());
        assertTrue(CookieUtils.parseCookies("").isEmpty());
        assertEquals("", CookieUtils.formatCookies(Map.of()));
    }
}
