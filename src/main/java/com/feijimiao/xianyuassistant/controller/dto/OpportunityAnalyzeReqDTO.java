package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * AI分析商品请求DTO
 */
@Data
public class OpportunityAnalyzeReqDTO {
    private String itemId;
    private Long accountId;
    private String researchKeyword;
    private String title;
    private Double price;
    private String imageUrl;
    private String category;
    private String location;
    private Integer wantCount;
    private Integer viewCount;
}
