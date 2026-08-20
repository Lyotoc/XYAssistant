package com.feijimiao.xianyuassistant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 商品分析实体类
 */
@Data
@TableName("opportunity_analysis")
public class OpportunityAnalysis {

    @TableId(type = IdType.AUTO)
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

    private String createdTime;
}
