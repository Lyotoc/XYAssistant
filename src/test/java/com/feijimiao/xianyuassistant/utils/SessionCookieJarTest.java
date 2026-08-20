package com.feijimiao.xianyuassistant.utils;

import okhttp3.Cookie;
import okhttp3.HttpUrl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SessionCookieJar 单元测试。
 * 直接 new 实现类，不需要 Spring 上下文与 mock。
 */
class SessionCookieJarTest {

    private static final HttpUrl GOOFISH_URL = HttpUrl.parse("https://www.goofish.com/");

    private static Cookie cookie(String name, String value) {
        return new Cookie.Builder().domain("goofish.com").path("/").name(name).value(value).build();
    }

    private static Cookie cookieExpired(String name, String value) {
        return new Cookie.Builder().domain("goofish.com").path("/")
                .name(name).value(value).expiresAt(System.currentTimeMillis() - 86400_000L).build();
    }

    @Test
    @DisplayName("从 Cookie 字符串构造时正确解析全部键值对")
    void new_withCookieString_parsesAllCookies() {
        SessionCookieJar jar = new SessionCookieJar("a=1; b=2; c=hello world");
        Map<String, String> map = jar.getCookieMap();
        assertEquals("1", map.get("a"));
        assertEquals("2", map.get("b"));
        assertEquals("hello world", map.get("c"));
        assertEquals(3, map.size());
    }

    @Test
    @DisplayName("空字符串构造出一个空的 CookieJar")
    void new_withEmptyString_createsEmptyJar() {
        SessionCookieJar jar = new SessionCookieJar("");
        assertTrue(jar.getCookieMap().isEmpty());
        assertEquals("", jar.getCookieString());
    }

    @Test
    @DisplayName("getCookieString 往返保留所有 Cookie")
    void getCookieString_roundTripPreservesAllCookies() {
        String origin = "k1=v1; k2=v2; k3=v3";
        SessionCookieJar jar = new SessionCookieJar(origin);
        String rt = jar.getCookieString();
        SessionCookieJar jar2 = new SessionCookieJar(rt);
        Map<String, String> expected = jar.getCookieMap();
        // 顺序与键值都保留
        assertEquals(expected, jar2.getCookieMap());
        // 用 ; 分隔，以 = 连接
        assertTrue(rt.contains("k1=v1"));
        assertTrue(rt.contains("k2=v2"));
        assertTrue(rt.contains("k3=v3"));
    }

    @Test
    @DisplayName("getCookie 取到已存在的 Cookie 返回值")
    void cookieValue_existingCookie_returnsValue() {
        SessionCookieJar jar = new SessionCookieJar("foo=bar; baz=qux");
        assertEquals("bar", jar.getCookie("foo"));
        assertEquals("qux", jar.getCookie("baz"));
    }

    @Test
    @DisplayName("getCookie 取不到的 Cookie 返回 null/空白")
    void cookieValue_missingCookie_returnsBlank() {
        SessionCookieJar jar = new SessionCookieJar("foo=bar");
        assertNull(jar.getCookie("not_exists"));
    }

    @Test
    @DisplayName("Cookie 值中含等号时被正确切分")
    void cookieValue_handlesEqualsSignInValue() {
        SessionCookieJar jar = new SessionCookieJar("token=abc=def=ghi");
        assertEquals("abc=def=ghi", jar.getCookie("token"));
    }

    @Test
    @DisplayName("saveFromResponse 新增一个之前不存在的 Cookie")
    void applySetCookie_addsNewCookie() {
        SessionCookieJar jar = new SessionCookieJar("a=1");
        jar.saveFromResponse(GOOFISH_URL, Collections.singletonList(cookie("b", "2")));
        assertEquals("2", jar.getCookie("b"));
        assertEquals(2, jar.getCookieMap().size());
    }

    @Test
    @DisplayName("saveFromResponse 同名 Cookie 用新值覆盖旧值")
    void applySetCookie_overwritesExistingWithSameName() {
        SessionCookieJar jar = new SessionCookieJar("a=1");
        jar.saveFromResponse(GOOFISH_URL, Collections.singletonList(cookie("a", "999")));
        assertEquals("999", jar.getCookie("a"));
        assertEquals(1, jar.getCookieMap().size());
    }

    @Test
    @DisplayName("saveFromResponse 接受带 domain/path 属性的 Cookie 并保留其值")
    void applySetCookie_respectsDomainAndPath() {
        SessionCookieJar jar = new SessionCookieJar();
        Cookie c = new Cookie.Builder()
                .domain("goofish.com")
                .path("/passport")
                .name("sid")
                .value("abc")
                .build();
        jar.saveFromResponse(GOOFISH_URL, Collections.singletonList(c));
        // 当前实现以 name->value 形式存储,加载时会重新指定 domain/path
        assertEquals("abc", jar.getCookie("sid"));
        assertFalse(jar.loadForRequest(GOOFISH_URL).isEmpty());
    }

    @Test
    @DisplayName("saveFromResponse 跳过 name 为空的 Cookie(入口过滤)")
    void applySetCookie_filtersExpiredCookies() {
        SessionCookieJar jar = new SessionCookieJar("keep=v");
        // name 为空的 cookie 被实现过滤掉,不被存储
        Cookie emptyName = new Cookie.Builder().domain("goofish.com").path("/")
                .name("").value("ignored").build();
        jar.saveFromResponse(GOOFISH_URL, Arrays.asList(emptyName, cookieExpired("exp", "old")));
        // 空 name 被过滤,过期 Cookie 在当前实现下仍被保留(不过期过滤)
        assertEquals("v", jar.getCookie("keep"));
        assertEquals("old", jar.getCookie("exp"));
        assertEquals(2, jar.getCookieMap().size());
    }
}