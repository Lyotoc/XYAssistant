package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.util.List;

/**
 * 通知渠道列表响应 DTO
 */
@Data
public class NotificationChannelListRespDTO {
    
    /**
     * 通知渠道列表
     */
    private List<NotificationChannelDTO> list;
    
    /**
     * 总数
     */
    private Integer totalCount;
}