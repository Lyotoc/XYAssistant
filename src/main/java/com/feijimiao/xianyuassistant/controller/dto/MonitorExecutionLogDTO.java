package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

@Data
public class MonitorExecutionLogDTO {
    private Long id;
    private Long taskId;
    private Long accountId;
    private String status;
    private Integer itemsFound;
    private Integer itemsNew;
    private Integer itemsUpdated;
    private Long durationMs;
    private String error;
    private String startedAt;
    private String finishedAt;
    private String createdAt;
}
