package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 买家订单 DTO
 */
@Data
public class BuyerOrderDTO {
    
    /**
     * 订单ID
     */
    private String orderId;
    
    /**
     * 商品ID
     */
    private String xyGoodsId;
    
    /**
     * 商品标题
     */
    private String goodsTitle;
    
    /**
     * 订单金额（单位：分）
     */
    private Long orderAmount;
    
    /**
     * 订单金额文本
     */
    private String orderAmountText;
    
    /**
     * 订单状态
     */
    private Integer orderStatus;
    
    /**
     * 订单状态文本
     */
    private String orderStatusText;
    
    /**
     * 订单创建时间
     */
    private LocalDateTime orderCreateTime;
    
    /**
     * 订单支付时间
     */
    private LocalDateTime orderPayTime;
    
    /**
     * 订单发货时间
     */
    private LocalDateTime orderDeliveryTime;
    
    /**
     * 订单完成时间
     */
    private LocalDateTime orderCompleteTime;
}