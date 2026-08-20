package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 发布地址响应DTO
 */
@Data
public class PublishAddressRespDTO {
    private Long id;
    private String name;
    private String searchKeyword;
    private Long accountId;
    private Integer weight;
    private Integer sortOrder;
    private Boolean isEnabled;
    private Integer useCount;
    private String lastUsedAt;
    private String remark;
    private String createdTime;
    private String updatedTime;
}
