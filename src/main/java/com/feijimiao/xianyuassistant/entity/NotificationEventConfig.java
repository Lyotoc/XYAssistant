package com.feijimiao.xianyuassistant.entity;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class NotificationEventConfig {
    private Long id;
    private String eventType;
    private Integer enabled;
    private String channelIds;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
