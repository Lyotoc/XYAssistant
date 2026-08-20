package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.*;
import com.feijimiao.xianyuassistant.service.NotificationService;
import com.feijimiao.xianyuassistant.service.impl.NotificationSseService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/notification")
@CrossOrigin(origins = "*")
public class NotificationController {

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationSseService notificationSseService;

    // ============ SMTP 配置（多记录） ============

    @GetMapping("/smtp-configs")
    public ResultObject<List<SmtpConfigDTO>> getSmtpConfigs() {
        return notificationService.getSmtpConfigs();
    }

    @GetMapping("/smtp-config/{id}")
    public ResultObject<SmtpConfigDTO> getSmtpConfig(@PathVariable Long id) {
        return notificationService.getSmtpConfig(id);
    }

    @PostMapping("/smtp-config")
    public ResultObject<Void> saveSmtpConfig(@RequestBody SmtpConfigReqDTO reqDTO) {
        return notificationService.saveSmtpConfig(reqDTO);
    }

    @DeleteMapping("/smtp-config/{id}")
    public ResultObject<Void> deleteSmtpConfig(@PathVariable Long id) {
        return notificationService.deleteSmtpConfig(id);
    }

    @PostMapping("/smtp-config/{id}/test")
    public ResultObject<String> testSmtpConfig(@PathVariable Long id) {
        return notificationService.testSmtpConfig(id);
    }

    // ============ 事件通知配置 ============

    @GetMapping("/event-configs")
    public ResultObject<List<EventConfigDTO>> getEventConfigs() {
        return notificationService.getEventConfigs();
    }

    @PostMapping("/event-config")
    public ResultObject<Void> saveEventConfig(@RequestBody EventConfigReqDTO reqDTO) {
        return notificationService.saveEventConfig(reqDTO);
    }

    // ============ 通知渠道 ============

    @GetMapping("/channels")
    public ResultObject<NotificationChannelListRespDTO> getChannels() {
        return notificationService.getChannels();
    }

    @PostMapping("/channels/create")
    public ResultObject<NotificationChannelDTO> createChannel(@RequestBody NotificationChannelReqDTO reqDTO) {
        return notificationService.createChannel(reqDTO);
    }

    @PostMapping("/channels/update")
    public ResultObject<NotificationChannelDTO> updateChannel(@RequestBody NotificationChannelReqDTO reqDTO) {
        return notificationService.updateChannel(reqDTO);
    }

    @DeleteMapping("/channels/delete/{id}")
    public ResultObject<Boolean> deleteChannel(@PathVariable Long id) {
        return notificationService.deleteChannel(id);
    }

    @PostMapping("/channels/test/{id}")
    public ResultObject<Boolean> testChannel(@PathVariable Long id) {
        return notificationService.testChannel(id);
    }

    // ============ 通知日志 ============

    @PostMapping("/logs")
    public ResultObject<NotificationLogListRespDTO> getLogs(@RequestBody NotificationLogReqDTO reqDTO) {
        return notificationService.getLogs(reqDTO);
    }

    /**
     * 批量删除通知日志
     */
    @PostMapping("/logs/delete")
    public ResultObject<Integer> deleteLogs(@RequestBody java.util.List<Long> ids) {
        return notificationService.deleteLogs(ids);
    }

    // ============ SSE 推送通道 ============

    /**
     * SSE 订阅（前端启动时订阅一次，长连）
     */
    @GetMapping("/stream")
    public SseEmitter stream(@RequestParam(required = false) String clientId) {
        if (clientId == null || clientId.isEmpty()) {
            clientId = "c-" + UUID.randomUUID().toString();
        }
        return notificationSseService.subscribe(clientId);
    }

    /**
     * 前端事件上报（纯前端检测场景：toast 已弹，上报后端写日志，SSE 不回推本连接）
     */
    @PostMapping("/event")
    public ResultObject<Void> reportEvent(@RequestBody EventReportReqDTO reqDTO) {
        notificationService.emitEventInternal(
                reqDTO.getEventType(),
                reqDTO.getTitle(),
                reqDTO.getContent(),
                reqDTO.getContextKey(),
                reqDTO.getClientId(),
                reqDTO.getSticky() != null && reqDTO.getSticky());
        return ResultObject.success(null);
    }
}
