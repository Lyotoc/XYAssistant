package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 通知日志请求 DTO
 */
@Data
public class NotificationLogReqDTO {
    
    /**
     * 事件类型筛选（可选）
     */
    private String eventType;
    
    /**
     * 状态筛选（可选）
     */
    private Integer status;

    /**
     * 上下文键筛选（可选，模糊匹配，如 "accountId:1"）
     */
    private String contextKey;

    /**
     * 页码
     */
    private Integer pageNum = 1;
    
    /**
     * 每页大小
     */
    private Integer pageSize = 20;
}