package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 撤回消息请求 DTO
 */
@Data
public class RecallMessageReqDTO {
    
    /**
     * 闲鱼账号ID
     */
    private Long accountId;
    
    /**
     * 消息ID
     */
    private String messageId;
}