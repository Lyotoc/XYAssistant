package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 买家订单查询请求 DTO
 */
@Data
public class BuyerOrdersReqDTO {
    
    /**
     * 闲鱼账号ID
     */
    private Long accountId;
    
    /**
     * 买家用户ID
     */
    private String buyerUserId;
    
    /**
     * 页码（从1开始）
     */
    private Integer pageNum = 1;
    
    /**
     * 每页大小
     */
    private Integer pageSize = 10;
}