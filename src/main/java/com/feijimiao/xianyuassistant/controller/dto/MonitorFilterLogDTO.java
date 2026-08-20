package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

@Data
public class MonitorFilterLogDTO {
    private Long id;
    private Long taskId;
    private String itemId;
    private String itemTitle;
    private Integer filterMode;
    private Integer passed;
    private String reason;
    private Integer notified;
    private String createdAt;
}
