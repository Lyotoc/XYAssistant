package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 发布日志响应DTO
 */
@Data
public class PublishLogRespDTO {
    private Long id;
    private Long accountId;
    private String title;
    private String description;
    private String price;
    private String status;
    private String itemUrl;
    private String itemId;
    private String errorMessage;
    private String resolvedAddress;
    private String screenshot;
    private String createdTime;
    private String updatedTime;
}
