package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 会话列表请求 DTO
 */
@Data
public class ChatConversationReqDTO {
    
    /**
     * 闲鱼账号ID（可选，用于筛选特定账号的会话）
     */
    private Long accountId;
    
    /**
     * 页码（从1开始）
     */
    private Integer pageNum = 1;
    
    /**
     * 每页大小
     */
    private Integer pageSize = 20;

    /**
     * 闲鱼游标；首次不传，后续使用响应 nextCursor。
     */
    private Long cursor;
}
