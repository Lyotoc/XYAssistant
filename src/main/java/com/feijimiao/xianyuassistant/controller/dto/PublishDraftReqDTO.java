package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 发布草稿请求DTO
 */
@Data
public class PublishDraftReqDTO {

    /**
     * 草稿ID（可选，更新时传入）
     */
    private Long id;

    /**
     * 关联闲鱼账号ID
     */
    private Long xianyuAccountId;

    /**
     * 商品标题（闲鱼限制30字）
     */
    private String title;

    /**
     * 商品描述
     */
    private String description;

    /**
     * 售价（元）
     */
    private Double price;

    /**
     * 原价（划线价，可选）
     */
    private Double originalPrice;

    /**
     * 图片列表（前端传数组，后端转为JSON字符串存储）
     */
    private List<Map<String, String>> images;

    /**
     * 封面图片索引（从0开始）
     */
    private Integer coverImageIndex;

    /**
     * 分类ID
     */
    private String categoryId;

    /**
     * 分类名称
     */
    private String categoryName;

    /**
     * 品牌（可选）
     */
    private String brand;

    /**
     * 运费类型: 1=包邮, 2=自付
     */
    private Integer shippingType;

    /**
     * 地址搜索关键词
     */
    private String addressKeyword;

    /**
     * 地址名称
     */
    private String addressName;

    private Map<String, Object> addressSnapshot;

    /**
     * 备注（可选）
     */
    private String remark;
    /** 商品规格组，格式为 [{name, values, imageEnabled}] */
    private List<Map<String, Object>> specGroups;
}
