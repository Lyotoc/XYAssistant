package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

import java.util.List;

/**
 * 发布草稿 AI 优化请求DTO
 * <p>
 * 基于当前表单的原信息（标题/描述/售价/图片），由 AI 生成优化后的标题、描述与推荐售价。
 * 供上架商品浮窗统一调用（商品管理上架、商机发现发布均复用）。
 */
@Data
public class AiOptimizeReqDTO {

    /**
     * 当前标题（原信息）
     */
    private String title;

    /**
     * 当前描述（原信息，可空）
     */
    private String description;

    /**
     * 当前售价（原信息，可空）
     */
    private Double price;

    /**
     * 原价（可空）
     */
    private Double originalPrice;

    /**
     * 分类名称（可空）
     */
    private String categoryName;

    /**
     * 品牌（可空）
     */
    private String brand;

    /**
     * 商品成色（可空）
     */
    private String conditionName;

    /**
     * 图片 URL 列表（可空；当前文本模型仅用于标记是否有图，不读取图片内容）
     */
    private List<String> imageUrls;
}
