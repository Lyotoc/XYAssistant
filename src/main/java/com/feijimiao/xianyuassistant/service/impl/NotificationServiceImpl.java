package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.*;
import com.feijimiao.xianyuassistant.entity.*;
import com.feijimiao.xianyuassistant.mapper.*;
import com.feijimiao.xianyuassistant.service.NotificationService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class NotificationServiceImpl implements NotificationService {

    @Autowired
    private XianyuNotificationChannelMapper channelMapper;
    @Autowired
    private XianyuNotificationLogMapper logMapper;
    @Autowired
    private NotificationSmtpConfigMapper smtpConfigMapper;
    @Autowired
    private NotificationEventConfigMapper eventConfigMapper;

    @Autowired
    private NotificationSseService notificationSseService;

    private final ConcurrentHashMap<String, Long> lastNotificationTimes = new ConcurrentHashMap<>();
    private static final long DEDUP_INTERVAL_MS = 30 * 60 * 1000;
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final List<String> EVENT_TYPE_ORDER = List.of(
        "ws_disconnect", "cookie_expire", "kami_low", "delivery_fail", "captcha", "monitor_alert", "monitor_fail"
    );
    private static final Map<String, String> EVENT_TYPE_NAMES = new LinkedHashMap<>();
    static {
        EVENT_TYPE_NAMES.put("ws_disconnect", "WebSocket 断连");
        EVENT_TYPE_NAMES.put("cookie_expire", "Cookie 过期");
        EVENT_TYPE_NAMES.put("kami_low", "卡密库存不足");
        EVENT_TYPE_NAMES.put("delivery_fail", "发货失败");
        EVENT_TYPE_NAMES.put("captcha", "触发验证码");
        EVENT_TYPE_NAMES.put("monitor_alert", "商品监控告警");
        EVENT_TYPE_NAMES.put("monitor_fail", "商品监控失败");
    }

    // ============ SMTP 配置（多记录） ============

    @Override
    public ResultObject<List<SmtpConfigDTO>> getSmtpConfigs() {
        try {
            List<NotificationSmtpConfig> configs = smtpConfigMapper.findAll();
            List<SmtpConfigDTO> dtoList = new ArrayList<>();
            if (configs != null) {
                for (NotificationSmtpConfig c : configs) {
                    dtoList.add(toSmtpConfigDTO(c));
                }
            }
            return ResultObject.success(dtoList);
        } catch (Exception e) {
            log.error("获取SMTP配置列表失败", e);
            return ResultObject.failed("获取SMTP配置列表失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<SmtpConfigDTO> getSmtpConfig(Long id) {
        try {
            if (id == null) return ResultObject.validateFailed("id不能为空");
            NotificationSmtpConfig config = smtpConfigMapper.findById(id);
            if (config == null) return ResultObject.failed("SMTP配置不存在");
            return ResultObject.success(toSmtpConfigDTO(config));
        } catch (Exception e) {
            log.error("获取SMTP配置失败", e);
            return ResultObject.failed("获取SMTP配置失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<Void> saveSmtpConfig(SmtpConfigReqDTO reqDTO) {
        try {
            if (reqDTO.getName() == null || reqDTO.getName().isEmpty())
                return ResultObject.validateFailed("名称不能为空");
            if (reqDTO.getHost() == null || reqDTO.getHost().isEmpty())
                return ResultObject.validateFailed("SMTP服务器不能为空");
            if (reqDTO.getUsername() == null || reqDTO.getUsername().isEmpty())
                return ResultObject.validateFailed("用户名不能为空");
            if (reqDTO.getPassword() == null || reqDTO.getPassword().isEmpty())
                return ResultObject.validateFailed("密码不能为空");
            if (reqDTO.getFromAddr() == null || reqDTO.getFromAddr().isEmpty())
                return ResultObject.validateFailed("发件人邮箱不能为空");

            NotificationSmtpConfig config = new NotificationSmtpConfig();
            config.setName(reqDTO.getName());
            config.setDescription(reqDTO.getDescription());
            config.setHost(reqDTO.getHost());
            config.setPort(reqDTO.getPort() != null ? reqDTO.getPort() : 465);
            config.setUsername(reqDTO.getUsername());
            config.setPassword(reqDTO.getPassword());
            config.setFromAddr(reqDTO.getFromAddr());
            config.setSslEnabled(reqDTO.getSslEnabled() != null ? reqDTO.getSslEnabled() : 1);

            if (reqDTO.getId() != null) {
                config.setId(reqDTO.getId());
                NotificationSmtpConfig existing = smtpConfigMapper.findById(reqDTO.getId());
                if (existing == null) return ResultObject.failed("SMTP配置不存在");
                smtpConfigMapper.update(config);
                log.info("SMTP配置已更新: id={}, name={}", reqDTO.getId(), reqDTO.getName());
            } else {
                smtpConfigMapper.insert(config);
                log.info("SMTP配置已新增: id={}, name={}", config.getId(), reqDTO.getName());
            }
            return ResultObject.success(null);
        } catch (Exception e) {
            log.error("保存SMTP配置失败", e);
            return ResultObject.failed("保存SMTP配置失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<Void> deleteSmtpConfig(Long id) {
        try {
            if (id == null) return ResultObject.validateFailed("id不能为空");
            NotificationSmtpConfig config = smtpConfigMapper.findById(id);
            if (config == null) return ResultObject.failed("SMTP配置不存在");

            // 检查是否有邮件渠道引用此配置
            List<XianyuNotificationChannel> channels = channelMapper.findAll();
            if (channels != null) {
                for (XianyuNotificationChannel ch : channels) {
                    if ("email".equals(ch.getType())) {
                        String smtpConfigId = extractJsonValue(ch.getConfig(), "smtpConfigId");
                        if (smtpConfigId != null && smtpConfigId.equals(String.valueOf(id))) {
                            return ResultObject.failed("该SMTP配置正在被渠道「" + ch.getName() + "」引用，请先修改该渠道");
                        }
                    }
                }
            }

            smtpConfigMapper.deleteById(id);
            log.info("SMTP配置已删除: id={}", id);
            return ResultObject.success(null);
        } catch (Exception e) {
            log.error("删除SMTP配置失败", e);
            return ResultObject.failed("删除SMTP配置失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<String> testSmtpConfig(Long id) {
        try {
            if (id == null) return ResultObject.validateFailed("id不能为空");
            NotificationSmtpConfig config = smtpConfigMapper.findById(id);
            if (config == null) return ResultObject.failed("SMTP配置不存在");
            String error = sendTestEmail(config);
            if (error == null) {
                return ResultObject.success("测试邮件发送成功，请检查收件箱");
            } else {
                return ResultObject.failed(error);
            }
        } catch (Exception e) {
            log.error("测试SMTP失败", e);
            return ResultObject.failed("测试SMTP失败: " + e.getMessage());
        }
    }

    // ============ 事件通知配置 ============

    @Override
    public ResultObject<List<EventConfigDTO>> getEventConfigs() {
        try {
            List<NotificationEventConfig> configs = eventConfigMapper.findAll();
            Set<String> configuredTypes = new HashSet<>();
            List<EventConfigDTO> result = new ArrayList<>();

            for (NotificationEventConfig config : configs) {
                configuredTypes.add(config.getEventType());
                EventConfigDTO dto = toEventConfigDTO(config);
                result.add(dto);
            }

            for (Map.Entry<String, String> entry : EVENT_TYPE_NAMES.entrySet()) {
                if (!configuredTypes.contains(entry.getKey())) {
                    EventConfigDTO dto = new EventConfigDTO();
                    dto.setEventType(entry.getKey());
                    dto.setEventTypeName(entry.getValue());
                    dto.setEnabled(("monitor_alert".equals(entry.getKey()) || "monitor_fail".equals(entry.getKey())) ? 0 : 1);
                    dto.setChannelIds(null);
                    result.add(dto);
                }
            }

            result.sort(Comparator.comparingInt(e -> EVENT_TYPE_ORDER.indexOf(e.getEventType())));
            return ResultObject.success(result);
        } catch (Exception e) {
            log.error("获取事件通知配置失败", e);
            return ResultObject.failed("获取事件通知配置失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<Void> saveEventConfig(EventConfigReqDTO reqDTO) {
        try {
            if (reqDTO.getEventType() == null || reqDTO.getEventType().isEmpty()) {
                return ResultObject.validateFailed("事件类型不能为空");
            }
            NotificationEventConfig existing = eventConfigMapper.findByEventType(reqDTO.getEventType());
            if (existing != null) {
                existing.setEnabled(reqDTO.getEnabled() != null ? reqDTO.getEnabled() : 1);
                existing.setChannelIds(reqDTO.getChannelIds());
                eventConfigMapper.update(existing);
            } else {
                NotificationEventConfig config = new NotificationEventConfig();
                config.setEventType(reqDTO.getEventType());
                config.setEnabled(reqDTO.getEnabled() != null ? reqDTO.getEnabled() : 1);
                config.setChannelIds(reqDTO.getChannelIds());
                eventConfigMapper.insert(config);
            }
            return ResultObject.success(null);
        } catch (Exception e) {
            log.error("保存事件通知配置失败", e);
            return ResultObject.failed("保存事件通知配置失败: " + e.getMessage());
        }
    }

    // ============ 通知渠道 ============

    @Override
    public ResultObject<NotificationChannelListRespDTO> getChannels() {
        try {
            List<XianyuNotificationChannel> channels = channelMapper.findAll();
            List<NotificationChannelDTO> dtoList = new ArrayList<>();
            if (channels != null) {
                for (XianyuNotificationChannel channel : channels) {
                    dtoList.add(toChannelDTO(channel));
                }
            }
            NotificationChannelListRespDTO respDTO = new NotificationChannelListRespDTO();
            respDTO.setList(dtoList);
            respDTO.setTotalCount(dtoList.size());
            return ResultObject.success(respDTO);
        } catch (Exception e) {
            log.error("获取通知渠道列表失败", e);
            return ResultObject.failed("获取通知渠道列表失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<NotificationChannelDTO> createChannel(NotificationChannelReqDTO reqDTO) {
        try {
            if (reqDTO.getType() == null || reqDTO.getType().isEmpty())
                return ResultObject.validateFailed("type不能为空");
            if (reqDTO.getName() == null || reqDTO.getName().isEmpty())
                return ResultObject.validateFailed("name不能为空");
            if (reqDTO.getConfig() == null || reqDTO.getConfig().isEmpty())
                return ResultObject.validateFailed("config不能为空");

            XianyuNotificationChannel channel = new XianyuNotificationChannel();
            channel.setType(reqDTO.getType());
            channel.setName(reqDTO.getName());
            channel.setConfig(reqDTO.getConfig());
            channel.setEnabled(reqDTO.getEnabled() != null ? reqDTO.getEnabled() : 1);
            channelMapper.insert(channel);
            return ResultObject.success(toChannelDTO(channel));
        } catch (Exception e) {
            log.error("创建通知渠道失败", e);
            return ResultObject.failed("创建通知渠道失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<NotificationChannelDTO> updateChannel(NotificationChannelReqDTO reqDTO) {
        try {
            if (reqDTO.getId() == null) return ResultObject.validateFailed("id不能为空");
            XianyuNotificationChannel channel = channelMapper.findById(reqDTO.getId());
            if (channel == null) return ResultObject.failed("通知渠道不存在");
            channel.setType(reqDTO.getType());
            channel.setName(reqDTO.getName());
            channel.setConfig(reqDTO.getConfig());
            channel.setEnabled(reqDTO.getEnabled() != null ? reqDTO.getEnabled() : 1);
            channelMapper.update(channel);
            return ResultObject.success(toChannelDTO(channel));
        } catch (Exception e) {
            log.error("更新通知渠道失败", e);
            return ResultObject.failed("更新通知渠道失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<Boolean> deleteChannel(Long id) {
        try {
            if (id == null) return ResultObject.validateFailed("id不能为空");
            XianyuNotificationChannel channel = channelMapper.findById(id);
            if (channel == null) return ResultObject.failed("通知渠道不存在");
            channelMapper.deleteById(id);
            return ResultObject.success(true);
        } catch (Exception e) {
            log.error("删除通知渠道失败", e);
            return ResultObject.failed("删除通知渠道失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<Boolean> testChannel(Long id) {
        try {
            if (id == null) return ResultObject.validateFailed("id不能为空");
            XianyuNotificationChannel channel = channelMapper.findById(id);
            if (channel == null) return ResultObject.failed("通知渠道不存在");
            boolean success = sendTestNotification(channel);
            return success ? ResultObject.success(true) : ResultObject.failed("测试通知发送失败");
        } catch (Exception e) {
            log.error("测试通知渠道失败", e);
            return ResultObject.failed("测试通知渠道失败: " + e.getMessage());
        }
    }

    // ============ 通知日志 ============

    @Override
    public ResultObject<NotificationLogListRespDTO> getLogs(NotificationLogReqDTO reqDTO) {
        try {
            int pageNum = reqDTO.getPageNum() != null && reqDTO.getPageNum() > 0 ? reqDTO.getPageNum() : 1;
            int pageSize = reqDTO.getPageSize() != null && reqDTO.getPageSize() > 0 ? reqDTO.getPageSize() : 20;
            int offset = (pageNum - 1) * pageSize;

            int totalCount;
            List<XianyuNotificationLog> logs;

            if (reqDTO.getEventType() != null && !reqDTO.getEventType().isEmpty()) {
                totalCount = logMapper.countByEventType(reqDTO.getEventType());
                logs = logMapper.findByEventType(reqDTO.getEventType(), pageSize, offset);
            } else if (reqDTO.getStatus() != null) {
                totalCount = logMapper.countByStatus(reqDTO.getStatus());
                logs = logMapper.findByStatus(reqDTO.getStatus(), pageSize, offset);
            } else if (reqDTO.getContextKey() != null && !reqDTO.getContextKey().isEmpty()) {
                String like = "%" + reqDTO.getContextKey() + "%";
                totalCount = logMapper.countByContextKeyLike(like);
                logs = logMapper.findByContextKeyLike(like, pageSize, offset);
            } else {
                totalCount = logMapper.countAll();
                logs = logMapper.findAll(pageSize, offset);
            }

            List<NotificationLogDTO> dtoList = new ArrayList<>();
            if (logs != null) {
                for (XianyuNotificationLog logEntry : logs) {
                    dtoList.add(toLogDTO(logEntry));
                }
            }

            int totalPage = (int) Math.ceil((double) totalCount / pageSize);
            if (totalPage == 0 && totalCount > 0) totalPage = 1;

            NotificationLogListRespDTO respDTO = new NotificationLogListRespDTO();
            respDTO.setList(dtoList);
            respDTO.setTotalCount(totalCount);
            respDTO.setPageNum(pageNum);
            respDTO.setPageSize(pageSize);
            respDTO.setTotalPage(totalPage);
            return ResultObject.success(respDTO);
        } catch (Exception e) {
            log.error("获取通知日志列表失败", e);
            return ResultObject.failed("获取通知日志列表失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<Integer> deleteLogs(List<Long> ids) {
        try {
            if (ids == null || ids.isEmpty()) {
                return ResultObject.validateFailed("请选择要删除的日志");
            }
            int deleted = logMapper.deleteByIds(ids);
            log.info("批量删除通知日志: 请求{}条, 实际删除{}条", ids.size(), deleted);
            return ResultObject.success(deleted);
        } catch (Exception e) {
            log.error("批量删除通知日志失败", e);
            return ResultObject.failed("批量删除通知日志失败: " + e.getMessage());
        }
    }

    // ============ 统一事件入口 ============

    @Override
    @Async
    public void emitEvent(String eventType, String title, String content, String contextKey) {
        emitEventInternal(eventType, title, content, contextKey, null, false, false);
    }

    @Override
    @Async
    public void emitEvent(String eventType, String title, String content, String contextKey, boolean sticky) {
        emitEventInternal(eventType, title, content, contextKey, null, sticky, false);
    }

    @Override
    @Async
    public void emitEvent(String eventType, String title, String content, String contextKey, boolean sticky, boolean forceEmit) {
        emitEventInternal(eventType, title, content, contextKey, null, sticky, forceEmit);
    }

    @Override
    @Async
    public void emitEventInternal(String eventType, String title, String content, String contextKey, String skipClientId) {
        emitEventInternal(eventType, title, content, contextKey, skipClientId, false, false);
    }

    @Override
    @Async
    public void emitEventInternal(String eventType, String title, String content, String contextKey, String skipClientId, boolean sticky) {
        emitEventInternal(eventType, title, content, contextKey, skipClientId, sticky, false);
    }

    @Override
    @Async
    public void emitEventInternal(String eventType, String title, String content, String contextKey, String skipClientId, boolean sticky, boolean forceEmit) {
        try {
            long now = System.currentTimeMillis();
            // 去重键：eventType + ":" + contextKey（多账号各记一条）
            String dedupKey = eventType + ":" + (contextKey != null ? contextKey : "global");
            Long lastTime = lastNotificationTimes.get(dedupKey);

            // 1. 去重命中：写抑制日志，不推 SSE、不分发渠道（30min 内已推过）
            // forceEmit=true（持续性故障如无可用账号）跳过去重，确保每次失败都提醒用户
            if (!forceEmit && lastTime != null && (now - lastTime) < DEDUP_INTERVAL_MS) {
                log.debug("通知去重: dedupKey={} 在30分钟内已发送过，跳过", dedupKey);
                writeSuppressedLog(eventType, title, content, contextKey, "30分钟内去重");
                lastNotificationTimes.put(dedupKey, now);
                return;
            }

            // 2. 查事件配置
            NotificationEventConfig eventConfig = eventConfigMapper.findByEventType(eventType);

            // 3. 事件未启用：写抑制日志 + 推 SSE（让用户感知），不分发渠道
            if (eventConfig != null && eventConfig.getEnabled() != null && eventConfig.getEnabled() == 0) {
                log.debug("事件通知已关闭: eventType={}", eventType);
                writeSuppressedLog(eventType, title, content, contextKey, "事件通知未启用");
                notificationSseService.broadcast(eventType, title, content, contextKey, skipClientId, sticky);
                lastNotificationTimes.put(dedupKey, now);
                return;
            }

            // 4. 取目标渠道
            List<XianyuNotificationChannel> channels = getTargetChannels(eventConfig);

            // 5. 无可用渠道：写抑制日志 + 推 SSE（让用户感知），不分发渠道
            if (channels == null || channels.isEmpty()) {
                log.warn("没有可用的通知渠道: eventType={}", eventType);
                writeSuppressedLog(eventType, title, content, contextKey, "无可用通知渠道");
                notificationSseService.broadcast(eventType, title, content, contextKey, skipClientId, sticky);
                lastNotificationTimes.put(dedupKey, now);
                return;
            }

            // 6. 先推 SSE（跳过发起方客户端），保证 Toast 即时弹出，不被后续邮件/Webhook 发送阻塞
            notificationSseService.broadcast(eventType, title, content, contextKey, skipClientId, sticky);
            // 更新去重时间（提前到渠道分发前，避免分发期间重复事件绕过去重）
            lastNotificationTimes.put(dedupKey, now);

            // 7. 正常分发渠道：每渠道写一条 status=0 日志，发送后更新为 1/-1
            for (XianyuNotificationChannel channel : channels) {
                try {
                    XianyuNotificationLog logEntry = new XianyuNotificationLog();
                    logEntry.setChannelId(channel.getId());
                    logEntry.setEventType(eventType);
                    logEntry.setContextKey(contextKey);
                    logEntry.setTitle(title);
                    logEntry.setContent(content);
                    logEntry.setStatus(0);
                    logMapper.insert(logEntry);

                    boolean success = sendNotificationByChannel(channel, title, content);

                    logEntry.setStatus(success ? 1 : -1);
                    if (success) {
                        logEntry.setSentAt(LocalDateTime.now());
                    } else {
                        logEntry.setError("发送失败");
                    }
                    logMapper.update(logEntry);
                } catch (RuntimeException e) {
                    log.error("发送通知失败: channelId={}", channel.getId(), e);
                }
            }

        } catch (RuntimeException e) {
            log.error("发送通知失败: eventType={}", eventType, e);
        }
    }

    /**
     * 写抑制日志（status=-2），让用户在通知管理能看到「事件发生过但未发送」
     */
    private void writeSuppressedLog(String eventType, String title, String content, String contextKey, String reason) {
        try {
            XianyuNotificationLog logEntry = new XianyuNotificationLog();
            logEntry.setChannelId(null);
            logEntry.setEventType(eventType);
            logEntry.setContextKey(contextKey);
            logEntry.setTitle(title);
            logEntry.setContent(content);
            logEntry.setStatus(-2);
            logEntry.setError(reason);
            logMapper.insert(logEntry);
        } catch (Exception ex) {
            log.warn("写入抑制事件日志失败: eventType={}, reason={}", eventType, reason, ex);
        }
    }

    /**
     * @deprecated 内部转调 emitEvent(..., null)，过渡期保留
     */
    @Override
    @Deprecated
    @Async
    public void sendNotification(String eventType, String title, String content) {
        emitEvent(eventType, title, content, null);
    }

    private List<XianyuNotificationChannel> getTargetChannels(NotificationEventConfig eventConfig) {
        if (eventConfig != null && eventConfig.getChannelIds() != null && !eventConfig.getChannelIds().isEmpty()) {
            String[] ids = eventConfig.getChannelIds().split(",");
            List<XianyuNotificationChannel> result = new ArrayList<>();
            for (String idStr : ids) {
                try {
                    XianyuNotificationChannel ch = channelMapper.findById(Long.parseLong(idStr.trim()));
                    if (ch != null && ch.getEnabled() == 1) {
                        result.add(ch);
                    }
                } catch (NumberFormatException e) {
                    log.trace("解析渠道ID失败: {}", idStr, e);
                }
            }
            return result;
        }
        return channelMapper.findEnabled();
    }

    // ============ 渠道发送逻辑 ============

    private boolean sendTestNotification(XianyuNotificationChannel channel) {
        try {
            String title = "测试通知";
            String content = "这是一条测试通知，用于验证通知渠道配置是否正确。";
            return sendNotificationByChannel(channel, title, content);
        } catch (Exception e) {
            log.error("发送测试通知失败", e);
            return false;
        }
    }

    private boolean sendNotificationByChannel(XianyuNotificationChannel channel, String title, String content) {
        try {
            switch (channel.getType()) {
                case "email":
                    return sendEmailNotification(channel, title, content);
                case "webhook":
                    return sendWebhookNotification(channel, title, content);
                default:
                    log.warn("不支持的渠道类型: {}", channel.getType());
                    return false;
            }
        } catch (Exception e) {
            log.error("发送通知失败: channelId={}", channel.getId(), e);
            return false;
        }
    }

    private boolean sendEmailNotification(XianyuNotificationChannel channel, String title, String content) {
        try {
            String to = extractJsonValue(channel.getConfig(), "to");
            if (to == null || to.isEmpty()) {
                log.error("邮件配置缺少收件人: channelId={}", channel.getId());
                return false;
            }

            String smtpConfigIdStr = extractJsonValue(channel.getConfig(), "smtpConfigId");
            NotificationSmtpConfig smtpConfig = null;

            if (smtpConfigIdStr != null && !smtpConfigIdStr.isEmpty()) {
                try {
                    smtpConfig = smtpConfigMapper.findById(Long.parseLong(smtpConfigIdStr));
                } catch (NumberFormatException e) {
                    log.trace("解析smtpConfigId失败: {}", smtpConfigIdStr, e);
                }
            }

            if (smtpConfig == null) {
                log.warn("邮件渠道未指定SMTP配置或配置不存在，尝试使用首个可用配置: channelId={}", channel.getId());
                smtpConfig = smtpConfigMapper.findFirst();
            }

            if (smtpConfig == null) {
                log.warn("SMTP未配置，跳过发送: channelId={}", channel.getId());
                return false;
            }

            JavaMailSenderImpl mailSender = buildMailSender(smtpConfig);
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(smtpConfig.getFromAddr());
            helper.setTo(to);
            helper.setSubject("【闲鱼助手】" + title);
            helper.setText(buildHtmlContent(title, content), true);

            mailSender.send(message);
            log.info("邮件通知发送成功: to={}, smtpConfigId={}, title={}", to, smtpConfig.getId(), title);
            return true;
        } catch (Exception e) {
            log.error("发送邮件通知失败: channelId={}", channel.getId(), e);
            return false;
        }
    }

    private boolean sendWebhookNotification(XianyuNotificationChannel channel, String title, String content) {
        try {
            String configStr = channel.getConfig();
            String url = extractJsonValue(configStr, "url");
            if (url == null || url.isEmpty()) {
                log.error("Webhook配置缺少URL: channelId={}", channel.getId());
                return false;
            }

            String method = extractJsonValue(configStr, "method", "POST");
            String template = extractJsonValue(configStr, "template");
            String headersJson = extractJsonValue(configStr, "headers", "{}");

            if (template == null || template.isEmpty()) {
                template = "{\"msgtype\":\"text\",\"text\":{\"content\":\"[闲鱼助手] ${title}\\n${content}\"}}";
            }

            String body = template
                    .replace("${title}", escapeJson(title))
                    .replace("${content}", escapeJson(content))
                    .replace("${time}", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));

            HttpHeaders headers = new HttpHeaders();
            headers.set("Content-Type", "application/json");
            if (headersJson != null && headersJson.length() > 2) {
                try {
                    Map<String, String> headerMap = JSON.readValue(headersJson, new TypeReference<Map<String, String>>() {});
                    headerMap.forEach(headers::set);
                } catch (Exception e) {
                    log.warn("解析Webhook headers失败: {}", e.getMessage());
                }
            }

            HttpEntity<String> entity = new HttpEntity<>(body, headers);
            RestTemplate restTemplate = new RestTemplate();
            ResponseEntity<String> response = restTemplate.exchange(
                    url, HttpMethod.valueOf(method.toUpperCase()), entity, String.class);

            boolean success = response.getStatusCode().is2xxSuccessful();
            log.info("Webhook通知发送: url={}, status={}, success={}", url, response.getStatusCode(), success);
            return success;
        } catch (Exception e) {
            log.error("发送Webhook通知失败: channelId={}", channel.getId(), e);
            return false;
        }
    }

    // ============ 工具方法 ============

    private SmtpConfigDTO toSmtpConfigDTO(NotificationSmtpConfig config) {
        SmtpConfigDTO dto = new SmtpConfigDTO();
        dto.setId(config.getId());
        dto.setName(config.getName());
        dto.setDescription(config.getDescription());
        dto.setHost(config.getHost());
        dto.setPort(config.getPort());
        dto.setUsername(config.getUsername());
        dto.setPassword(config.getPassword());
        dto.setFromAddr(config.getFromAddr());
        dto.setSslEnabled(config.getSslEnabled());
        return dto;
    }

    private EventConfigDTO toEventConfigDTO(NotificationEventConfig config) {
        EventConfigDTO dto = new EventConfigDTO();
        dto.setId(config.getId());
        dto.setEventType(config.getEventType());
        dto.setEnabled(config.getEnabled());
        dto.setChannelIds(config.getChannelIds());
        dto.setEventTypeName(EVENT_TYPE_NAMES.getOrDefault(config.getEventType(), config.getEventType()));
        dto.setCreatedAt(config.getCreatedAt());
        dto.setUpdatedAt(config.getUpdatedAt());
        return dto;
    }

    private NotificationChannelDTO toChannelDTO(XianyuNotificationChannel channel) {
        NotificationChannelDTO dto = new NotificationChannelDTO();
        dto.setId(channel.getId());
        dto.setType(channel.getType());
        dto.setName(channel.getName());
        dto.setConfig(channel.getConfig());
        dto.setEnabled(channel.getEnabled());
        dto.setCreatedAt(channel.getCreatedAt());
        dto.setUpdatedAt(channel.getUpdatedAt());
        return dto;
    }

    private NotificationLogDTO toLogDTO(XianyuNotificationLog logEntry) {
        NotificationLogDTO dto = new NotificationLogDTO();
        dto.setId(logEntry.getId());
        dto.setChannelId(logEntry.getChannelId());
        dto.setEventType(logEntry.getEventType());
        dto.setTitle(logEntry.getTitle());
        dto.setContent(logEntry.getContent());
        dto.setStatus(logEntry.getStatus());
        dto.setError(logEntry.getError());
        dto.setContextKey(logEntry.getContextKey());
        dto.setSentAt(logEntry.getSentAt());
        dto.setCreatedAt(logEntry.getCreatedAt());
        switch (logEntry.getStatus() != null ? logEntry.getStatus() : 0) {
            case 0: dto.setStatusText("待发送"); break;
            case 1: dto.setStatusText("已发送"); break;
            case -1: dto.setStatusText("失败"); break;
            case -2: dto.setStatusText("未发送"); break;
            default: dto.setStatusText("未知");
        }
        return dto;
    }

    private JavaMailSenderImpl buildMailSender(NotificationSmtpConfig config) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(config.getHost());
        sender.setPort(config.getPort() != null ? config.getPort() : 465);
        sender.setUsername(config.getUsername());
        sender.setPassword(config.getPassword());
        sender.setDefaultEncoding("UTF-8");

        Properties props = sender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", "true");
        if (config.getSslEnabled() == null || config.getSslEnabled() == 1) {
            props.put("mail.smtp.ssl.enable", "true");
            props.put("mail.smtp.socketFactory.class", "javax.net.ssl.SSLSocketFactory");
            props.put("mail.smtp.socketFactory.port", String.valueOf(config.getPort()));
        } else {
            props.put("mail.smtp.starttls.enable", "true");
        }
        props.put("mail.smtp.timeout", "10000");
        props.put("mail.smtp.connectiontimeout", "10000");
        return sender;
    }

    private String sendTestEmail(NotificationSmtpConfig config) {
        try {
            JavaMailSenderImpl mailSender = buildMailSender(config);
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(config.getFromAddr());
            helper.setTo(config.getFromAddr());
            helper.setSubject("【闲鱼助手】邮箱配置测试");
            String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            helper.setText(buildTestEmailContent(time), true);
            mailSender.send(message);
            log.info("测试邮件发送成功: to={}, smtpConfig={}", config.getFromAddr(), config.getName());
            return null;
        } catch (Exception e) {
            log.error("测试邮件发送失败", e);
            return "发送失败: " + e.getMessage();
        }
    }

    private String extractJsonValue(String json, String key) {
        return extractJsonValue(json, key, null);
    }

    private String extractJsonValue(String json, String key, String defaultValue) {
        try {
            if (json != null && json.contains("\"" + key + "\"")) {
                int start = json.indexOf("\"" + key + "\"") + key.length() + 2;
                start = json.indexOf(":", start) + 1;
                while (start < json.length() && Character.isWhitespace(json.charAt(start))) start++;
                if (json.charAt(start) == '"') {
                    start++;
                    StringBuilder sb = new StringBuilder();
                    for (int i = start; i < json.length(); i++) {
                        char c = json.charAt(i);
                        if (c == '\\') { sb.append(json.charAt(++i)); }
                        else if (c == '"') { break; }
                        else { sb.append(c); }
                    }
                    return sb.toString();
                }
                int end = json.indexOf(",", start);
                if (end == -1) end = json.indexOf("}", start);
                if (end == -1) end = json.length();
                return json.substring(start, end).trim();
            }
        } catch (Exception e) {
            log.warn("解析JSON失败: key={}, json={}", key, json, e);
        }
        return defaultValue;
    }

    private String escapeJson(String str) {
        if (str == null) return "";
        return str.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private String buildHtmlContent(String title, String content) {
        return "<div style='font-family:Arial,sans-serif;max-width:600px;margin:0 auto;padding:20px;'>" +
                "<h2 style='color:#0A84FF;border-bottom:2px solid #0A84FF;padding-bottom:10px;'>闲鱼助手通知</h2>" +
                "<div style='background:#f5f5f7;border-radius:8px;padding:16px;margin:16px 0;'>" +
                "<p style='margin:8px 0;'><strong>标题：</strong>" + title + "</p>" +
                "<p style='margin:8px 0;white-space:pre-wrap;'><strong>内容：</strong><br/>" + content + "</p>" +
                "</div>" +
                "<div style='color:#999;font-size:12px;margin-top:20px;border-top:1px solid #eee;padding-top:10px;'>" +
                "此邮件由闲鱼助手自动发送，请勿回复" +
                "</div></div>";
    }

    private String buildTestEmailContent(String time) {
        return "<div style='font-family:Arial,sans-serif;max-width:600px;margin:0 auto;padding:20px;'>" +
                "<h2 style='color:#34c759;border-bottom:2px solid #34c759;padding-bottom:10px;'>邮箱配置测试</h2>" +
                "<div style='background:#f0f9ff;border-radius:8px;padding:16px;margin:16px 0;'>" +
                "<p style='margin:8px 0;'><strong>发送时间：</strong>" + time + "</p>" +
                "<p style='margin:8px 0;color:#34c759;'>恭喜！您的邮箱通知配置已正常工作。</p>" +
                "</div>" +
                "<div style='color:#999;font-size:12px;margin-top:20px;border-top:1px solid #eee;padding-top:10px;'>" +
                "此邮件由闲鱼助手自动发送，请勿回复" +
                "</div></div>";
    }
}
