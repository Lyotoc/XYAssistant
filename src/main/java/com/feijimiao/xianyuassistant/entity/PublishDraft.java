package com.feijimiao.xianyuassistant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 发布草稿实体类
 */
@Data
@TableName("xianyu_publish_draft")
public class PublishDraft {

    @TableId(type = IdType.AUTO)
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
     * 图片列表JSON格式
     */
    private String images;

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
     * 成色ID: 1=全新, 2=99新, 3=95新, 4=9成新, 5=8成新
     */
    private Integer conditionId;

    /**
     * 成色名称
     */
    private String conditionName;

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

    /** 完整闲鱼POI快照JSON，供接口发布直接构造itemAddrDTO。 */
    private String addressSnapshot;

    /**
     * 备注（可选）
     */
    private String remark;
    /** 商品规格组 JSON，最多两组 */
    private String specGroups;

    /**
     * 状态: 0=草稿, 1=发布中, 2=已发布, 3=发布失败
     */
    private Integer status;

    /**
     * 最近一次发布失败原因（失败后仍可保留在草稿箱重试）
     */
    private String errorMessage;

    /**
     * 创建时间
     */
    private String createdTime;

    /**
     * 更新时间
     */
    private String updatedTime;
}
