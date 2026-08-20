package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.mapper.XianyuNotificationLogMapper;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationLogCleanupTaskTest {

    @Test
    void deletesLogsCreatedMoreThanTwoDaysAgo() {
        XianyuNotificationLogMapper mapper = mock(XianyuNotificationLogMapper.class);
        Clock clock = Clock.fixed(
                Instant.parse("2026-07-05T04:30:00Z"),
                ZoneId.of("Asia/Shanghai")
        );
        LocalDateTime expectedCutoff = LocalDateTime.of(2026, 7, 3, 12, 30);
        when(mapper.deleteCreatedBefore(expectedCutoff)).thenReturn(3);

        NotificationLogCleanupTask task = new NotificationLogCleanupTask(mapper, clock);

        task.cleanupExpiredLogs();

        verify(mapper).deleteCreatedBefore(expectedCutoff);
    }
}
