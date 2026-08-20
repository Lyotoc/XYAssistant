package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.mapper.XianyuNotificationLogMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 定期清理过期的通知日志。
 */
@Slf4j
@Component
public class NotificationLogCleanupTask {

    static final int RETENTION_DAYS = 2;

    private final XianyuNotificationLogMapper notificationLogMapper;
    private final Clock clock;

    @Autowired
    public NotificationLogCleanupTask(XianyuNotificationLogMapper notificationLogMapper) {
        this(notificationLogMapper, Clock.systemDefaultZone());
    }

    NotificationLogCleanupTask(XianyuNotificationLogMapper notificationLogMapper, Clock clock) {
        this.notificationLogMapper = notificationLogMapper;
        this.clock = clock;
    }

    /**
     * 服务启动完成后立即清理一次。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void cleanupOnStartup() {
        cleanupExpiredLogs();
    }

    /**
     * 每天凌晨 3 点清理一次。
     */
    @Scheduled(cron = "0 0 3 * * *")
    public void cleanupDaily() {
        cleanupExpiredLogs();
    }

    void cleanupExpiredLogs() {
        LocalDateTime cutoff = LocalDateTime.now(clock).minusDays(RETENTION_DAYS);
        try {
            int deletedCount = notificationLogMapper.deleteCreatedBefore(cutoff);
            if (deletedCount > 0) {
                log.info("通知日志清理完成: cutoff={}, deletedCount={}", cutoff, deletedCount);
            }
        } catch (Exception e) {
            log.error("清理过期通知日志失败: cutoff={}", cutoff, e);
        }
    }
}
