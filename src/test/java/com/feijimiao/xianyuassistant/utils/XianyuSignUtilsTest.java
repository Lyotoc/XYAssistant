package com.feijimiao.xianyuassistant.utils;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * XianyuSignUtils 单元测试。
 * 纯静态方法,直接调用,不需要 mock。
 * 签名公式: MD5(token + "&" + timestamp + "&" + APP_KEY + "&" + data), APP_KEY="34839810"。
 */
class XianyuSignUtilsTest {

    private static final String APP_KEY = "34839810";

    /** 用与源码完全相同的算法独立计算一份期望签名,用于验证算法一致。 */
    private static String md5Hex(String msg) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] digest = md.digest(msg.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) {
                sb.append('0');
            }
            sb.append(hex);
        }
        return sb.toString();
    }

    private static String expectedSign(String token, String timestamp, String data) throws Exception {
        return md5Hex(token + "&" + timestamp + "&" + APP_KEY + "&" + data);
    }

    @Test
    @DisplayName("extractToken 从含下划线的 _m_h5_tk 中取出前半段 token")
    void extractToken_withValidCookie_returnsToken() {
        Map<String, String> cookies = new HashMap<>();
        cookies.put("_m_h5_tk", "abc123_1700000000000");
        assertEquals("abc123", XianyuSignUtils.extractToken(cookies));
    }

    @Test
    @DisplayName("_m_h5_tk 不含下划线时 extractToken 返回空串")
    void extractToken_withoutUnderscorePrefix_returnsBlank() {
        Map<String, String> cookies = new HashMap<>();
        cookies.put("_m_h5_tk", "noUnderscoreHere");
        assertEquals("", XianyuSignUtils.extractToken(cookies));
    }

    @Test
    @DisplayName("Cookie 中没有 _m_h5_tk 时 extractToken 返回空串")
    void extractToken_emptyCookie_returnsBlank() {
        Map<String, String> cookies = new HashMap<>();
        cookies.put("other", "x");
        assertEquals("", XianyuSignUtils.extractToken(cookies));
    }

    @Test
    @DisplayName("_m_h5_tk 值为 null 或 map 缺键时 extractToken 不抛异常,返回空串")
    void extractToken_malformedCookie_doesNotThrow() {
        Map<String, String> cookies = new HashMap<>();
        // null 值
        cookies.put("_m_h5_tk", null);
        assertDoesNotThrow(() -> XianyuSignUtils.extractToken(cookies));
        assertEquals("", XianyuSignUtils.extractToken(cookies));
        // 空串
        cookies.put("_m_h5_tk", "");
        assertDoesNotThrow(() -> XianyuSignUtils.extractToken(cookies));
        assertEquals("", XianyuSignUtils.extractToken(cookies));
    }

    @Test
    @DisplayName("用固定向量计算的签名与独立 MD5 计算结果一致")
    void sign_withFixedVector_producesExpectedSignature() throws Exception {
        String sig = XianyuSignUtils.generateSign("1700000000000", "fixedToken", "{\"k\":\"v\"}");
        String expected = expectedSign("fixedToken", "1700000000000", "{\"k\":\"v\"}");
        assertEquals(expected, sig);
        assertEquals(32, sig.length());
    }

    @Test
    @DisplayName("token 变化时签名随之变化")
    void sign_changesWhenCookieTokenChanges() {
        String s1 = XianyuSignUtils.generateSign("1", "tokenA", "data");
        String s2 = XianyuSignUtils.generateSign("1", "tokenB", "data");
        assertNotEquals(s1, s2);
    }

    @Test
    @DisplayName("签名算法为 MD5(32 位十六进制小写)")
    void sign_usesMD5Algorithm() throws Exception {
        String sig = XianyuSignUtils.generateSign("123", "tok", "dat");
        assertEquals(32, sig.length());
        assertEquals(expectedSign("tok", "123", "dat"), sig);
        // 全部为十六进制字符
        assertTrue(sig.matches("[0-9a-f]{32}"));
    }

    @Test
    @DisplayName("相同输入多次签名结果相同(确定性)")
    void sign_deterministicForSameInputs() {
        String s1 = XianyuSignUtils.generateSign("111", "t", "d");
        String s2 = XianyuSignUtils.generateSign("111", "t", "d");
        assertEquals(s1, s2);
    }

    @Test
    @DisplayName("签名对所有输入字段(token, timestamp, data)敏感,任一变化签名不同")
    void sign_sensitiveToAllInputFields() {
        String base = XianyuSignUtils.generateSign("ts", "tok", "data");
        // token 变
        assertNotEquals(base, XianyuSignUtils.generateSign("ts", "tok2", "data"));
        // timestamp 变
        assertNotEquals(base, XianyuSignUtils.generateSign("ts2", "tok", "data"));
        // data 变
        assertNotEquals(base, XianyuSignUtils.generateSign("ts", "tok", "data2"));
        // 注: appKey 与 cookie 不是 generateSign 的入参,APP_KEY 为内置常量
    }

    @Test
    @DisplayName("签名包含内置 APP_KEY=34839810,换 appKey 算出的签名不一致")
    void sign_appKeyDifferentProducesDifferentSignature() throws Exception {
        String sig = XianyuSignUtils.generateSign("1", "tok", "d");
        assertEquals(expectedSign("tok", "1", "d"), sig);
        // 若改用其它 appKey 独立计算,与内置 APP_KEY 的签名必然不同
        String wrong = md5Hex("tok" + "&" + "1" + "&" + "00000000" + "&" + "d");
        assertNotEquals(wrong, sig);
    }

    @Test
    @DisplayName("timestamp 参数变化时签名变化")
    void sign_tParameterChanges_signature() {
        String s1 = XianyuSignUtils.generateSign("100", "tok", "d");
        String s2 = XianyuSignUtils.generateSign("200", "tok", "d");
        assertNotEquals(s1, s2);
    }

    @Test
    @DisplayName("data 参数变化时签名变化")
    void sign_dataParameterChanges_signature() {
        String s1 = XianyuSignUtils.generateSign("1", "tok", "{\"a\":1}");
        String s2 = XianyuSignUtils.generateSign("1", "tok", "{\"a\":2}");
        assertNotEquals(s1, s2);
    }

    @Test
    @DisplayName("formatCookies 对有效 Map 输出包含全部键值对的字符串")
    void createHeaders_withValidInputs_includesAllRequiredFields() {
        // 注: 源码无 createHeaders,使用同类格式化方法 formatCookies 验证
        Map<String, String> cookies = new HashMap<>();
        cookies.put("k1", "v1");
        cookies.put("k2", "v2");
        String out = XianyuSignUtils.formatCookies(cookies);
        // HashMap 顺序不定,但全部键值对都以 k=v 形式出现
        assertTrue(out.contains("k1=v1"));
        assertTrue(out.contains("k2=v2"));
        // 两项之间用 "; " 分隔
        assertEquals(2, out.split(";\\s*").length);
    }

    @Test
    @DisplayName("formatCookies 对 null / 空 Map 返回空串(不抛异常)")
    void createHeaders_withInvalidInputs_throwsOrReturnsEmpty() {
        // 注: 源码无 createHeaders,使用同类格式化方法 formatCookies 验证
        assertEquals("", XianyuSignUtils.formatCookies(null));
        assertEquals("", XianyuSignUtils.formatCookies(Map.of()));
        assertDoesNotThrow(() -> XianyuSignUtils.formatCookies(null));
    }
}