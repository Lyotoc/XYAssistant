package com.feijimiao.xianyuassistant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 商机商品实体类
 */
@Data
@TableName("opportunity_product")
public class OpportunityProduct {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String title;

    private Double price;

    private String imageUrl;

    private Integer wantCount;

    private Integer viewCount;

    private String conditionName;

    private String location;

    private String sellerCredit;

    private String category;

    private String sourceUrl;

    private String sourceType;

    private Integer status;

    private String createdTime;

    private String updatedTime;
}
