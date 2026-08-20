package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.util.List;

/**
 * 通知日志列表响应 DTO
 */
@Data
public class NotificationLogListRespDTO {
    
    /**
     * 通知日志列表
     */
    private List<NotificationLogDTO> list;
    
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
}