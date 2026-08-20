package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 商机统计响应DTO
 */
@Data
public class OpportunityStatsRespDTO {
    private Integer totalProducts;
    private Integer analyzedCount;
    private Integer publishedCount;
    private Integer trendingCount;
    private Double avgProfitRate;
}
