package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 发送图片消息请求 DTO
 */
@Data
public class SendImageMessageReqDTO {
    
    /**
     * 闲鱼账号ID
     */
    private Long accountId;
    
    /**
     * 会话ID（sId）
     */
    private String cid;
    
    /**
     * 接收方用户ID
     */
    private String toId;
    
    /**
     * 图片URL
     */
    private String imageUrl;
    
    /**
     * 图片宽度
     */
    private Integer width;
    
    /**
     * 图片高度
     */
    private Integer height;
    
    /**
     * 会话ID（pnmId，用于保存消息）
     */
    private String pnmId;
}