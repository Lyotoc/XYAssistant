package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 聊天消息 DTO
 */
@Data
public class ChatMessageDTO {
    
    /**
     * 消息ID
     */
    private Long id;
    
    /**
     * 会话ID（pnmId）
     */
    private String pnmId;
    
    /**
     * 会话标识符（sId）
     */
    private String sId;
    
    /**
     * 闲鱼账号ID
     */
    private Long accountId;
    
    /**
     * 消息类型
     */
    private Integer contentType;
    
    /**
     * 消息内容
     */
    private String msgContent;
    
    /**
     * 发送者用户ID
     */
    private String senderUserId;
    
    /**
     * 发送者用户名
     */
    private String senderUserName;
    
    /**
     * 是否是自己发送的消息
     */
    private Boolean isSelf;
    
    /**
     * 消息链接
     */
    private String reminderUrl;
    
    /**
     * 商品ID
     */
    private String xyGoodsId;
    
    /**
     * 消息时间戳（毫秒）
     */
    private Long messageTime;
    
    /**
     * 创建时间
     */
    private LocalDateTime createTime;
    
    /**
     * 图片宽度（图片消息用）
     */
    private Integer imageWidth;
    
    /**
     * 图片高度（图片消息用）
     */
    private Integer imageHeight;
}