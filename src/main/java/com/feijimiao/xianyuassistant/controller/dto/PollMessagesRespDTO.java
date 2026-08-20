package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.util.List;

/**
 * 轮询新消息响应 DTO
 */
@Data
public class PollMessagesRespDTO {
    
    /**
     * 新消息列表
     */
    private List<ChatMessageDTO> messages;
    
    /**
     * 最新消息时间戳
     */
    private Long latestMessageTime;

    /**
     * 最新 WebSocket 入站事件的本地ID。
     */
    private Long latestEventId;
    
    /**
     * 是否有新消息
     */
    private Boolean hasNewMessages;
}
