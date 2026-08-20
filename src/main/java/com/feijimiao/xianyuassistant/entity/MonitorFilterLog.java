package com.feijimiao.xianyuassistant.entity;

import lombok.Data;

@Data
public class MonitorFilterLog {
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
