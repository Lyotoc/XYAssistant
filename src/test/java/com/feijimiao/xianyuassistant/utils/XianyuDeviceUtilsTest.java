package com.feijimiao.xianyuassistant.utils;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class XianyuDeviceUtilsTest {
    @Test
    @DisplayName("设备 ID 符合 UUID v4 格式并附带用户 ID")
    void OtherUtil_deviceId_preservesFormatAndUserId() {
        assertTrue(XianyuDeviceUtils.generateDeviceId("3888777108")
                .matches("[0-9A-F]{8}-[0-9A-F]{4}-4[0-9A-F]{3}-[89AB][0-9A-F]{3}-[0-9A-F]{12}-3888777108"));
    }
}
