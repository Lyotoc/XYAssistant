package com.feijimiao.xianyuassistant.entity;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 通知渠道实体
 */
@Data
public class XianyuNotificationChannel {
    
    /**
     * 主键ID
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
    private Integer enabled;
    
    /**
     * 创建时间
     */
    private LocalDateTime createdAt;
    
    /**
     * 更新时间
     */
    private LocalDateTime updatedAt;
}