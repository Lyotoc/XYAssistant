package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 热门趋势响应DTO
 */
@Data
public class OpportunityTrendRespDTO {
    private String keyword;
    private Integer heat;
    private String trend;
    private Double changeRate;
}
