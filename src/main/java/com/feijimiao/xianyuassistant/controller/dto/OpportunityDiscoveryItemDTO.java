package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 商机发现统一商品卡片。未被闲鱼接口返回的字段保持 null，不生成模拟值。
 */
@Data
public class OpportunityDiscoveryItemDTO {
    private String itemId;
    private String title;
    private Double price;
    private Double originalPrice;
    private String imageUrl;
    private List<String> imageUrls = new ArrayList<>();
    private Integer wantCount;
    private String city;
    private String sellerId;
    private String sellerNick;
    private String categoryId;
    private String sourceType;
    private String sourceChannel;
    private String sourceUrl;
}
