package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.entity.*;
import com.feijimiao.xianyuassistant.mapper.*;
import com.feijimiao.xianyuassistant.service.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.*;

@Slf4j
@Service
public class MonitorExecuteServiceImpl implements MonitorExecuteService {

    @Autowired
    private MonitorTaskMapper taskMapper;

    @Autowired
    private MonitorItemMapper itemMapper;

    @Autowired
    private MonitorPriceHistoryMapper priceHistoryMapper;

    @Autowired
    private MonitorExecutionLogMapper execLogMapper;

    @Autowired
    private MonitorSearchService searchService;

    @Autowired
    private MonitorFilterNotifyService filterNotifyService;

    @Autowired
    private AccountService accountService;

    @Autowired
    private NotificationService notificationService;

    @Async
    public void asyncExecuteTask(MonitorTask task) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        MonitorExecutionLog execLog = new MonitorExecutionLog();
        execLog.setTaskId(task.getId());
        execLog.setStatus("running");
        execLog.setStartedAt(sdf.format(new Date()));
        execLogMapper.insert(execLog);

        try {
            Long accountId = selectAvailableAccount(task);
            if (accountId == null) {
                throw new RuntimeException("无可用账号");
            }
            execLog.setAccountId(accountId);

            String cookie = accountService.getCookieByAccountId(accountId);
            if (cookie == null) {
                throw new RuntimeException("Cookie 无效");
            }

            long startTime = System.currentTimeMillis();
            List<Map<String, Object>> items = searchService.searchItems(
                task.getKeyword(),
                task.getPriceMin() != null ? task.getPriceMin().doubleValue() : null,
                task.getPriceMax() != null ? task.getPriceMax().doubleValue() : null,
                task.getPublishDays(),
                20,
                accountId,
                cookie
            );
            long duration = System.currentTimeMillis() - startTime;
            execLog.setDurationMs(duration);
            execLog.setItemsFound(items.size());

            ProcessResult result = processResults(task.getId(), items);
            execLog.setItemsNew(result.newCount);
            execLog.setItemsUpdated(result.updatedCount);

            task.setLastRunAt(sdf.format(new Date()));
            task.setLastError(null);
            taskMapper.updateRunStatus(task);

            execLog.setStatus("success");
            execLog.setFinishedAt(sdf.format(new Date()));
            execLogMapper.update(execLog);

            filterNotifyService.filterAndNotify(task);

        } catch (Exception e) {
            log.error("任务执行失败: taskId={}", task.getId(), e);
            task.setLastError(e.getMessage());
            taskMapper.updateRunStatus(task);

            execLog.setStatus("error");
            execLog.setError(e.getMessage());
            execLog.setFinishedAt(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
            execLogMapper.update(execLog);

            emitMonitorFailEvent(task, e);

            if (task.getFallbackAccountId() != null) {
                retryWithFallback(task);
            }
        }
    }

    /**
     * 上报监控任务执行失败事件（写日志 + SSE 推送）。
     * <p>"无可用账号" / "Cookie 无效" 类持续性故障用 sticky 持久化 toast（前端右上角、点 X 关闭），
     * 同时 forceEmit=true 跳过 30min 去重 — 用户每次失败都应被提醒，而不是被去重吞掉。
     * 其它执行异常走普通自动消失 toast（仍走 30min 去重，避免刷屏）。</p>
     */
    private void emitMonitorFailEvent(MonitorTask task, Exception e) {
        try {
            String errMsg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            String title = "监控任务执行失败 - " + task.getKeyword();
            String content = errMsg;
            boolean sticky = "无可用账号".equals(errMsg) || "Cookie 无效".equals(errMsg);
            boolean forceEmit = sticky;
            String contextKey = "monitor:" + task.getId();
            notificationService.emitEvent("monitor_fail", title, content, contextKey, sticky, forceEmit);
        } catch (Exception ex) {
            log.error("上报监控失败事件异常: taskId={}", task.getId(), ex);
        }
    }

    private Long selectAvailableAccount(MonitorTask task) {
        if (task.getAccountId() != null) {
            String cookie = accountService.getCookieByAccountId(task.getAccountId());
            if (cookie != null) return task.getAccountId();
        }
        if (task.getFallbackAccountId() != null) {
            String cookie = accountService.getCookieByAccountId(task.getFallbackAccountId());
            if (cookie != null) return task.getFallbackAccountId();
        }
        return null;
    }

    private void retryWithFallback(MonitorTask task) {
        try {
            MonitorTask fallbackTask = taskMapper.findById(task.getId());
            if (fallbackTask != null) {
                fallbackTask.setAccountId(task.getFallbackAccountId());
                asyncExecuteTask(fallbackTask);
            }
        } catch (Exception e) {
            log.error("回退执行也失败: taskId={}", task.getId(), e);
        }
    }

    @Override
    public void executeTask(MonitorTask task) {
        asyncExecuteTask(task);
    }

    @Override
    public void triggerNow(Long taskId) {
        MonitorTask task = taskMapper.findById(taskId);
        if (task != null) {
            asyncExecuteTask(task);
        }
    }

    static class ProcessResult {
        int newCount;
        int updatedCount;
        ProcessResult(int newCount, int updatedCount) {
            this.newCount = newCount;
            this.updatedCount = updatedCount;
        }
    }

    private ProcessResult processResults(Long taskId, List<Map<String, Object>> items) {
        int newCount = 0, updatedCount = 0;
        Set<String> seenItemIds = new HashSet<>();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

        for (Map<String, Object> item : items) {
            String itemId = extractItemId(item);
            if (itemId == null || seenItemIds.contains(itemId)) continue;
            seenItemIds.add(itemId);

            MonitorItem existing = itemMapper.findByTaskAndItemId(taskId, itemId);
            if (existing == null) {
                MonitorItem newItem = buildMonitorItem(taskId, item);
                if (newItem != null) {
                    newItem.setFirstSeenAt(sdf.format(new Date()));
                    newItem.setLastSeenAt(sdf.format(new Date()));
                    itemMapper.insert(newItem);
                    newCount++;
                }
            } else {
                BigDecimal currentPrice = parsePrice(item.get("price"));
                if (currentPrice != null && existing.getPrice() != null
                        && currentPrice.compareTo(existing.getPrice()) != 0) {
                    MonitorPriceHistory history = new MonitorPriceHistory();
                    history.setItemId(itemId);
                    history.setTaskId(taskId);
                    history.setOldPrice(existing.getPrice());
                    history.setNewPrice(currentPrice);
                    priceHistoryMapper.insert(history);

                    existing.setLastPrice(existing.getPrice());
                    existing.setPrice(currentPrice);
                    existing.setPriceChanged(currentPrice.compareTo(existing.getPrice()));
                } else {
                    existing.setPriceChanged(0);
                }
                existing.setLastSeenAt(sdf.format(new Date()));
                itemMapper.update(existing);
                updatedCount++;
            }
        }
        return new ProcessResult(newCount, updatedCount);
    }

    private String extractItemId(Map<String, Object> item) {
        Object id = item.get("itemId");
        if (id == null) id = item.get("id");
        if (id == null) id = item.get("item_id");
        return id != null ? id.toString() : null;
    }

    private BigDecimal parsePrice(Object price) {
        if (price == null) return null;
        try {
            if (price instanceof Number) return BigDecimal.valueOf(((Number) price).doubleValue());
            return new BigDecimal(price.toString().replaceAll("[^\\d.]", ""));
        } catch (Exception e) {
            return null;
        }
    }

    private MonitorItem buildMonitorItem(Long taskId, Map<String, Object> item) {
        String itemId = extractItemId(item);
        if (itemId == null) return null;

        MonitorItem mi = new MonitorItem();
        mi.setTaskId(taskId);
        mi.setItemId(itemId);
        mi.setTitle(getString(item, "title"));
        mi.setPrice(parsePrice(item.get("price")));
        mi.setPriceChanged(0);
        mi.setSellerId(getString(item, "sellerId"));
        mi.setSellerName(getString(item, "sellerName"));
        mi.setSellerCredit(getInt(item, "sellerCredit"));
        mi.setImageUrl(getString(item, "imageUrl"));
        mi.setItemUrl(getString(item, "itemUrl"));
        mi.setPublishTime(getString(item, "publishTime"));
        mi.setProcessed(0);
        return mi;
    }

    private String getString(Map<String, Object> map, String key) {
        Object v = map.get(key);
        return v != null ? v.toString() : null;
    }

    private Integer getInt(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) return null;
        if (v instanceof Number) return ((Number) v).intValue();
        try { return Integer.parseInt(v.toString()); } catch (Exception e) { return null; }
    }
}
