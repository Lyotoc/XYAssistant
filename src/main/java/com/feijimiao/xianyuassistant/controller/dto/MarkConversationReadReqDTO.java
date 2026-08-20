package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

@Data
public class MarkConversationReadReqDTO {
    private Long accountId;
    private String cid;
    private String lastMessageId;
}
