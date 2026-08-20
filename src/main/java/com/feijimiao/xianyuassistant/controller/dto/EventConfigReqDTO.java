package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

@Data
public class EventConfigReqDTO {
    private Long id;
    private String eventType;
    private Integer enabled = 1;
    private String channelIds;
}
