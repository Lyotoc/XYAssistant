package com.feijimiao.xianyuassistant.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class XianyuBrowserPublisherTest {

    @Test
    void normalizesCategoryNamesForPageMatching() {
        assertEquals("数码", XianyuBrowserPublisher.normalizeCategory(" 数码产品 "));
        assertEquals("母婴", XianyuBrowserPublisher.normalizeCategory("母婴用品"));
    }

    @Test
    void failureResultCarriesStableErrorCode() {
        XianyuBrowserPublisher.PublishResult result =
                XianyuBrowserPublisher.PublishResult.failedWithCode("CAPTCHA_REQUIRED", "需要验证");

        assertFalse(result.isSuccess());
        assertEquals("CAPTCHA_REQUIRED", result.getErrorCode());
        assertEquals("需要验证", result.getMessage());
    }
}
