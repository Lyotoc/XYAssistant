package com.feijimiao.xianyuassistant.entity;

import lombok.Data;

@Data
public class MonitorExecutionLog {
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
