package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

import java.util.List;

/**
 * 商品批量保存草稿请求DTO
 * <p>
 * 将指定账号下的若干 XianyuGoodsInfo 批量组装为发布草稿，公共字段一次设置后应用到全部草稿。
 */
@Data
public class BatchSaveDraftReqDTO {

    /**
     * 源账号 A（草稿归属账号，仅作 DraftList 分组与来源标识，不作为发布目标）
     */
    private Long sourceAccountId;

    /**
     * XianyuGoodsInfo.xyGoodId 列表
     */
    private List<String> goodsIds;

    /**
     * 分类ID（通用项）
     */
    private String categoryId;

    /**
     * 分类名称（通用项）
     */
    private String categoryName;

    /**
     * 成色ID: 1=全新, 2=99新, 3=95新, 4=9成新, 5=8成新（通用项）
     */
    private Integer conditionId;

    /**
     * 成色名称（通用项）
     */
    private String conditionName;

    /**
     * 运费类型: 1=包邮, 2=自付（通用项）
     */
    private Integer shippingType;

    /**
     * 地址搜索关键词（通用项，复用地址池）
     */
    private String addressKeyword;

    /**
     * 地址名称（通用项）
     */
    private String addressName;

    /**
     * 品牌（可选，通用项）
     */
    private String brand;

    /**
     * 让某个具体商品（xyGoodId）可单独覆盖通用项，缺省时不覆盖。
     * key = xyGoodId，value = 覆盖字段。
     */
    private java.util.Map<String, OverrideItem> overrides;

    @Data
    public static class OverrideItem {
        /** 标题（截断 30 字） */
        private String title;
        /** 描述 */
        private String description;
        /** 售价 */
        private Double price;
        /** 图片 JSON 字符串（ImageItem[]） */
        private String images;
        /** 封面索引 */
        private Integer coverImageIndex;
        /** 分类 / 成色 / 运费 / 地址 / 品牌覆盖 */
        private String categoryId;
        private String categoryName;
        private Integer conditionId;
        private String conditionName;
        private Integer shippingType;
        private String addressKeyword;
        private String addressName;
        private String brand;
        /** 原价 */
        private Double originalPrice;
        /** 商品规格组 JSON */
        private String specGroups;
    }
}
