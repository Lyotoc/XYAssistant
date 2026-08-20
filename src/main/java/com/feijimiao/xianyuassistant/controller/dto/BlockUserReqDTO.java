package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 拉黑用户请求 DTO
 */
@Data
public class BlockUserReqDTO {
    
    /**
     * 闲鱼账号ID
     */
    private Long accountId;
    
    /**
     * 要拉黑的用户ID
     */
    private String userId;
}