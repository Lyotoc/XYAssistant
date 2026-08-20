package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class EventConfigDTO {
    private Long id;
    private String eventType;
    private Integer enabled;
    private String channelIds;
    private String eventTypeName;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
