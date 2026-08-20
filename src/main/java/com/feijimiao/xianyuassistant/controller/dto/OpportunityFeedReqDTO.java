package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

@Data
public class OpportunityFeedReqDTO {
    private Long accountId;
    private String channelId;
    private boolean refresh;
}
