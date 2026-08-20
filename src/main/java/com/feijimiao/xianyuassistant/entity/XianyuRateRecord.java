package com.feijimiao.xianyuassistant.entity;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 评价记录实体
 */
@Data
public class XianyuRateRecord {
    
    /**
     * 主键ID
     */
    private Long id;
    
    /**
     * 闲鱼账号ID
     */
    private Long accountId;
    
    /**
     * 订单ID
     */
    private String orderId;
    
    /**
     * 买家用户ID
     */
    private String buyerUserId;
    
    /**
     * 会话ID（用于发送小红花消息）
     */
    private String sId;
    
    /**
     * 评价内容
     */
    private String content;
    
    /**
     * 状态：0=待评价，1=已发送，-1=失败
     */
    private Integer status;
    
    /**
     * 错误信息
     */
    private String error;
    
    /**
     * 发送时间
     */
    private LocalDateTime sentAt;
    
    /**
     * 创建时间
     */
    private LocalDateTime createdAt;
}