package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

import java.util.List;

/**
 * 发布草稿 AI 优化响应DTO
 */
@Data
public class AiOptimizeRespDTO {
    /**
     * 优化后标题
     */
    private String rewrittenTitle;

    /**
     * 优化后描述
     */
    private String rewrittenDesc;

    /**
     * 推荐售价
     */
    private Double recommendedPrice;

    /**
     * 价格区间下限
     */
    private Double minPrice;

    /**
     * 价格区间上限
     */
    private Double maxPrice;

    /**
     * AI 摘要/分析
     */
    private String summary;

    /**
     * 定价依据
     */
    private String priceReason;

    /**
     * 定价置信度：low / medium。当前没有实时成交数据，不返回 high。
     */
    private String priceConfidence;

    /**
     * 影响定价但当前缺失的信息。
     */
    private List<String> missingPriceFactors;

    /**
     * 是否使用了本地兜底结果，而非模型真实输出。
     */
    private boolean fallback;

    /**
     * 本次结果的能力或降级说明。
     */
    private String notice;

    /**
     * 当前调用是否实际分析了图片内容。
     */
    private boolean imageAnalyzed;
}
