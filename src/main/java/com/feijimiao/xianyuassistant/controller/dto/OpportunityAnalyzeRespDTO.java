package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * AI分析商品响应DTO
 */
@Data
public class OpportunityAnalyzeRespDTO {
    private Long id;
    private Long productId;
    private String aiSummary;
    private Double avgPrice;
    private Double minPrice;
    private Double maxPrice;
    private Integer activeCount;
    private Integer demandHeat;
    private String hotPoints;
    private String rewrittenTitle;
    private String rewrittenDesc;
    private Double recommendedPrice;
    private Double estimatedProfitRate;
    private String priceReason;
    private String createdTime;
    private Integer sampleCount;
    private Integer totalCount;
    private Double priceP25;
    private Double priceMedian;
    private Double priceP75;
    private Double currentPricePercentile;
    private Double wantMedian;
    private Double wantP75;
    private Double currentWantPercentile;
    private String confidence;
    private Boolean partial;
    private String analyzedAt;
}
