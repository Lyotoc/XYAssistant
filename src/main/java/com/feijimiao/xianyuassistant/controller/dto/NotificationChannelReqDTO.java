package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 通知渠道请求 DTO
 */
@Data
public class NotificationChannelReqDTO {
    
    /**
     * 主键ID（更新时必填）
     */
    private Long id;
    
    /**
     * 渠道类型：email, webhook
     */
    private String type;
    
    /**
     * 渠道名称
     */
    private String name;
    
    /**
     * 配置信息（JSON格式）
     */
    private String config;
    
    /**
     * 是否启用
     */
    private Integer enabled = 1;
}