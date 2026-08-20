package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 聊天消息列表请求 DTO
 */
@Data
public class ChatMessageReqDTO {
    
    /**
     * 会话ID（pnmId）
     */
    private String pnmId;

    /**
     * 真实会话 ID。pnmId 仅为旧客户端兼容别名。
     */
    private String cid;
    
    /**
     * 闲鱼账号ID
     */
    private Long accountId;
    
    /**
     * 页码（从1开始）
     */
    private Integer pageNum = 1;
    
    /**
     * 每页大小
     */
    private Integer pageSize = 50;

    private Long cursor;
}
