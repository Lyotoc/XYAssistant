package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.*;

import java.util.List;

public interface NotificationService {

    // === SMTP 配置（多记录） ===
    ResultObject<List<SmtpConfigDTO>> getSmtpConfigs();
    ResultObject<SmtpConfigDTO> getSmtpConfig(Long id);
    ResultObject<Void> saveSmtpConfig(SmtpConfigReqDTO reqDTO);
    ResultObject<Void> deleteSmtpConfig(Long id);
    ResultObject<String> testSmtpConfig(Long id);

    // === 事件通知配置 ===
    ResultObject<List<EventConfigDTO>> getEventConfigs();
    ResultObject<Void> saveEventConfig(EventConfigReqDTO reqDTO);

    // === 通知渠道 ===
    ResultObject<NotificationChannelListRespDTO> getChannels();
    ResultObject<NotificationChannelDTO> createChannel(NotificationChannelReqDTO reqDTO);
    ResultObject<NotificationChannelDTO> updateChannel(NotificationChannelReqDTO reqDTO);
    ResultObject<Boolean> deleteChannel(Long id);
    ResultObject<Boolean> testChannel(Long id);

    // === 通知日志 ===
    ResultObject<NotificationLogListRespDTO> getLogs(NotificationLogReqDTO reqDTO);

    /**
     * 批量删除通知日志
     * @param ids 日志ID列表
     * @return 删除条数
     */
    ResultObject<Integer> deleteLogs(List<Long> ids);

    // === 统一事件入口 ===

    /**
     * 【统一事件入口】写日志 + 分发渠道 + SSE 推送。
     * <p>所有 7 类事件（cookie_expire/ws_disconnect/kami_low/delivery_fail/captcha/monitor_alert/monitor_fail）
     * 的上报均应经此方法，保证 Toast 与日志成对出现。</p>
     * @param eventType  事件类型
     * @param title      通知标题
     * @param content    通知内容
     * @param contextKey 去重上下文键 (如 "accountId:123")，可为 null
     */
    void emitEvent(String eventType, String title, String content, String contextKey);

    /**
     * 【统一事件入口 - sticky 版】与 emitEvent 相同，额外控制前端 Toast 形态。
     * <p>sticky=true 时前端用持久化 toast（右上角、需手动关闭，适合需要用户感知的严重事件如无可用账号）。</p>
     */
    void emitEvent(String eventType, String title, String content, String contextKey, boolean sticky);

    /**
     * 【统一事件入口 - sticky + 跳过去重 版】
     * <p>forceEmit=true 时跳过 30min 事件级去重（仍写日志），适用于持续性故障（如无可用账号）：
     * 用户希望每次失败都收到提醒，而不是被 30min 去重吞掉。</p>
     */
    void emitEvent(String eventType, String title, String content, String contextKey, boolean sticky, boolean forceEmit);

    /**
     * 【内部入口】支持 SSE 推送时跳过发起方客户端（纯前端检测场景由 /event 接口调用）。
     * @param skipClientId SSE 推送时跳过的客户端ID，可为 null（推给所有人）
     */
    void emitEventInternal(String eventType, String title, String content, String contextKey, String skipClientId);

    /**
     * 【内部入口 - sticky 版】
     * @param sticky true=前端用持久化 toast
     */
    void emitEventInternal(String eventType, String title, String content, String contextKey, String skipClientId, boolean sticky);

    /**
     * 【内部入口 - sticky + 跳过去重 版】
     */
    void emitEventInternal(String eventType, String title, String content, String contextKey, String skipClientId, boolean sticky, boolean forceEmit);

    /**
     * @deprecated 内部转调 emitEvent(..., null)，过渡期保留，后续删除。请改用 {@link #emitEvent}
     */
    @Deprecated
    void sendNotification(String eventType, String title, String content);
}
