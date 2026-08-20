package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 发布草稿响应。数据库中的 images 为 JSON 字符串，对外始终返回数组。
 */
@Data
public class PublishDraftRespDTO {
    private Long id;
    private Long xianyuAccountId;
    private String title;
    private String description;
    private Double price;
    private Double originalPrice;
    private List<Map<String, String>> images;
    private Integer coverImageIndex;
    private String categoryId;
    private String categoryName;
    private String brand;
    private Integer shippingType;
    private String addressKeyword;
    private String addressName;
    private Map<String, Object> addressSnapshot;
    private String remark;
    private List<Map<String, Object>> specGroups;
    private Integer status;
    private String errorMessage;
    private String createdTime;
    private String updatedTime;
}
