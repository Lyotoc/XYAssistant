package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 发布地址请求DTO
 */
@Data
public class PublishAddressReqDTO {
    private String name;
    private String searchKeyword;
    private Long accountId;
    private Integer weight;
    private Integer sortOrder;
    private Boolean isEnabled;
    private String remark;
}
