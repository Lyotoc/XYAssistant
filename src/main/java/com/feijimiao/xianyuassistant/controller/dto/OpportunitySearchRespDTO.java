package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 搜索商机商品响应DTO
 */
@Data
public class OpportunitySearchRespDTO {
    /** 闲鱼平台商品ID，前端收藏、缓存和详情关联必须使用此字段。 */
    private String itemId;
    /** @deprecated 历史临时ID，仅为兼容旧客户端保留。 */
    @Deprecated
    private Long id;
    private String title;
    private Double price;
    private String imageUrl;
    private Integer wantCount;
    private Integer viewCount;
    private String conditionName;
    private String location;
    /** 可用于个人主页和店铺接口的纯数字卖家ID。 */
    private String sellerId;
    /** 搜索接口返回的匿名化卖家令牌，不可作为真实 sellerId 使用。 */
    private String sellerToken;
    private String sellerNick;
    private String sellerCredit;
    private String category;
    private String sourceUrl;
    private String sourceType;
    private Integer status;
    private String createdTime;
}
