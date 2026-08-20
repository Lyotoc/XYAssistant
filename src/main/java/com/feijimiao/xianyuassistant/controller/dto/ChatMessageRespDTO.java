package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.util.List;

/**
 * 聊天消息列表响应 DTO
 */
@Data
public class ChatMessageRespDTO {
    
    /**
     * 消息列表
     */
    private List<ChatMessageDTO> list;
    
    /**
     * 总数
     */
    private Integer totalCount;
    
    /**
     * 当前页码
     */
    private Integer pageNum;
    
    /**
     * 每页大小
     */
    private Integer pageSize;
    
    /**
     * 总页数
     */
    private Integer totalPage;
    
    /**
     * 会话信息
     */
    private ConversationDTO conversation;

    private Long nextCursor;
    private Boolean hasMore;
    /**
     * false 表示闲鱼未对该会话提供普通聊天历史协议，不能把它伪装成空会话。
     */
    private Boolean historyAvailable;
    private String historyMessage;
}
