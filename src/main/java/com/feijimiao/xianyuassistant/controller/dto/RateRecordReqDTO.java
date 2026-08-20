package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 评价记录请求 DTO
 */
@Data
public class RateRecordReqDTO {
    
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
     * 评价内容
     */
    private String content;
    
    /**
     * 状态筛选（可选）
     */
    private Integer status;
    
    /**
     * 页码
     */
    private Integer pageNum = 1;
    
    /**
     * 每页大小
     */
    private Integer pageSize = 20;
}