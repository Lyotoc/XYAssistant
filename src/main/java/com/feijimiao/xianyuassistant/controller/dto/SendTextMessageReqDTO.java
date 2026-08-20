package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 发送文本消息请求 DTO
 */
@Data
public class SendTextMessageReqDTO {
    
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
     * 消息文本内容
     */
    private String text;
    
    /**
     * 会话ID（pnmId，用于保存消息）
     */
    private String pnmId;
}