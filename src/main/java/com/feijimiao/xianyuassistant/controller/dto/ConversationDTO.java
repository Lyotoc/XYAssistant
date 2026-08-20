package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 会话列表 DTO
 */
@Data
public class ConversationDTO {

    /**
     * 真实会话 ID（网页协议中的 cid）。
     */
    private String cid;
    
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
     * 闲鱼账号备注
     */
    private String accountNote;
    
    /**
     * 买家用户ID
     */
    private String buyerUserId;
    
    /**
     * 买家用户名
     */
    private String buyerUserName;
    
    /**
     * 买家头像（预留）
     */
    private String buyerAvatar;
    
    /**
     * 商品ID
     */
    private String xyGoodsId;
    
    /**
     * 商品标题
     */
    private String goodsTitle;
    
    /**
     * 最后一条消息内容
     */
    private String lastMessage;
    
    /**
     * 最后消息类型
     */
    private Integer lastContentType;
    
    /**
     * 最后消息时间戳（毫秒）
     */
    private Long lastMessageTime;
    
    /**
     * 未读消息数量
     */
    private Integer unreadCount;
    
    /**
     * 消息总数
     */
    private Integer totalCount;

    private String lastMessageId;
    private Integer sessionType;
    private Boolean pinned;
    private Boolean visible;
}
