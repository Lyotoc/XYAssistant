package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

@Data
public class OpportunitySuggestionReqDTO {
    private Long accountId;
    private boolean refresh;
}
