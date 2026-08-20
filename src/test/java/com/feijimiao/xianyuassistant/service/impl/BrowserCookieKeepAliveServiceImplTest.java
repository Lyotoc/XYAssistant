package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.config.PlaywrightManager;
import com.feijimiao.xianyuassistant.entity.XianyuCookie;
import com.feijimiao.xianyuassistant.mapper.XianyuCookieMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 浏览器Cookie保活服务单元测试
 */
@DisplayName("浏览器Cookie保活服务单元测试")
class BrowserCookieKeepAliveServiceImplTest {

    private BrowserCookieKeepAliveServiceImpl service;
    private PlaywrightManager playwrightManager;
    private XianyuCookieMapper cookieMapper;

    @BeforeEach
    void setUp() {
        playwrightManager = mock(PlaywrightManager.class);
        cookieMapper = mock(XianyuCookieMapper.class);
        service = new BrowserCookieKeepAliveServiceImpl(playwrightManager, cookieMapper);
    }

    @AfterEach
    void tearDown() {
        service.destroy();
    }

    @Test
    @DisplayName("浏览器保活开关关闭 - 直接返回false且不触碰浏览器")
    void keepAlive_browserDisabled_returnsFalse() {
        ReflectionTestUtils.setField(service, "browserEnabled", false);

        boolean result = service.keepAlive(3L);

        assertFalse(result);
        verify(playwrightManager, never()).createContext();
    }

    @Test
    @DisplayName("Cookie已标记过期(2) - 跳过浏览器保活且不写库")
    void keepAlive_cookieMarkedExpired_skips() {
        ReflectionTestUtils.setField(service, "browserEnabled", true);
        XianyuCookie expired = new XianyuCookie();
        expired.setId(1L);
        expired.setXianyuAccountId(3L);
        expired.setCookieText("cookie2=abc; _m_h5_tk=tk_1");
        expired.setCookieStatus(2);
        when(cookieMapper.selectOne(any())).thenReturn(expired);

        boolean result = service.keepAlive(3L);

        assertFalse(result);
        verify(playwrightManager, never()).createContext();
        verify(cookieMapper, never()).update(any(), any());
    }
}
