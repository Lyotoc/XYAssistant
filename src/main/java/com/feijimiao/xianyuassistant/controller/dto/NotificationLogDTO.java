package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 通知日志 DTO
 */
@Data
public class NotificationLogDTO {
    
    /**
     * 主键ID
     */
    private Long id;
    
    /**
     * 通知渠道ID
     */
    private Long channelId;
    
    /**
     * 事件类型
     */
    private String eventType;
    
    /**
     * 通知标题
     */
    private String title;
    
    /**
     * 通知内容
     */
    private String content;
    
    /**
     * 状态：0=待发送，1=已发送，-1=失败
     */
    private Integer status;
    
    /**
     * 状态文本
     */
    private String statusText;
    
    /**
     * 错误信息
     */
    private String error;

    /**
     * 去重上下文键，如 'accountId:123'，可为空
     */
    private String contextKey;

    /**
     * 发送时间
     */
    private LocalDateTime sentAt;
    
    /**
     * 创建时间
     */
    private LocalDateTime createdAt;
}