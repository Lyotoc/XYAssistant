package com.feijimiao.xianyuassistant.entity;

import lombok.Data;

@Data
public class MonitorCategory {
    private Long id;
    private String name;
    private Integer sortOrder;
    private String createdAt;
    private String updatedAt;
}
