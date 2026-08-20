package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 前端事件上报请求 DTO
 * <p>纯前端检测场景：前端 notify 弹 Toast 后，POST /api/notification/event 上报后端写日志。</p>
 */
@Data
public class EventReportReqDTO {
    /** 事件类型 */
    private String eventType;
    /** 通知标题 */
    private String title;
    /** 通知内容 */
    private String content;
    /** 去重上下文键 (如 "accountId:123") */
    private String contextKey;
    /** 发起方客户端ID，SSE 推送时跳过本连接，避免双弹 */
    private String clientId;
    /** 是否持久化 toast（前端已 sticky 弹时透传给后端） */
    private Boolean sticky;
}
