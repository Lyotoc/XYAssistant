package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 批量发布状态响应DTO
 */
@Data
public class BatchStatusRespDTO {
    private String batchId;
    private Integer total;
    private Integer successCount;
    private Integer failedCount;
    private Integer pendingCount;
    private String status; // running / completed
    private Map<String, AccountPublishStatus> accountStatuses;

    @Data
    public static class AccountPublishStatus {
        private Long accountId;
        private String status; // running / success / failed
        private Integer total;
        private Integer successCount;
        private Integer failedCount;
        private String errorMessage;
        private List<String> publishedUrls;
    }
}
