package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 发布结果响应DTO
 */
@Data
public class OpportunityPublishRespDTO {
    private Boolean success;
    private String message;
    private String publishUrl;
}
