package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 批量发布响应DTO
 */
@Data
public class BatchPublishRespDTO {
    private String batchId;
    private Integer total;
    private String message;
}
