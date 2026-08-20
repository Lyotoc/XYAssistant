package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

@Data
public class MonitorCategoryRespDTO {
    private Long id;
    private String name;
    private Integer sortOrder;
    private String createdAt;
    private String updatedAt;
}
