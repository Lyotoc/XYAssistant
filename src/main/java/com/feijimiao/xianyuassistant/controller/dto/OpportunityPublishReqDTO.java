package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

import java.util.List;

/**
 * 发布到闲鱼请求DTO
 */
@Data
public class OpportunityPublishReqDTO {
    private String title;
    private String description;
    private Double price;
    private String imageUrl;
    private List<String> imageUrls;
    private String accountId;
}
