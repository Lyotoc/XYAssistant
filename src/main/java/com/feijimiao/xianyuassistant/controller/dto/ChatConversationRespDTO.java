package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.util.List;

/**
 * 会话列表响应 DTO
 */
@Data
public class ChatConversationRespDTO {
    
    /**
     * 会话列表
     */
    private List<ConversationDTO> list;
    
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

    private Long nextCursor;
    private Boolean hasMore;
    /**
     * 会话主数据成功、辅助用户资料降级时的可读提示。
     */
    private String profileWarning;
}
