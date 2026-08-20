package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 轮询新消息请求 DTO
 */
@Data
public class PollMessagesReqDTO {
    
    /**
     * 闲鱼账号ID
     */
    private Long accountId;
    
    /**
     * 最后消息时间戳（毫秒）
     */
    private Long lastMessageTime;

    /**
     * 与最后消息时间戳配套的本地事件ID。新客户端传入后可避免同毫秒消息遗漏；
     * 为空时保持旧客户端仅按时间戳轮询的行为。
     */
    private Long lastEventId;
}
