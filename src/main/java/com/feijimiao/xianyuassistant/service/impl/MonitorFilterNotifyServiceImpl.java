package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.entity.*;
import com.feijimiao.xianyuassistant.mapper.*;
import com.feijimiao.xianyuassistant.service.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Slf4j
@Service
public class MonitorFilterNotifyServiceImpl implements MonitorFilterNotifyService {

    @Autowired
    private MonitorItemMapper itemMapper;

    @Autowired
    private MonitorFilterLogMapper filterLogMapper;

    @Autowired
    private AIService aiService;

    @Autowired
    private NotificationService notificationService;

    @Override
    public void filterAndNotify(MonitorTask task) {
        try {
            List<MonitorItem> items = itemMapper.findUncachedAiItems(task.getId());
            for (MonitorItem item : items) {
                boolean passed;
                String reason = null;

                if (task.getFilterMode() == 1) {
                    passed = conditionFilter(task, item);
                    if (!passed) reason = "未通过条件筛选";
                } else if (task.getFilterMode() == 2) {
                    AiFilterResult result = aiFilter(task, item);
                    passed = result.passed;
                    reason = result.reason;
                } else {
                    passed = true;
                }

                item.setFilterPassed(passed ? 1 : 0);
                if (task.getFilterMode() == 2) {
                    item.setAiFilterCached(1);
                }
                itemMapper.update(item);

                MonitorFilterLog logEntry = new MonitorFilterLog();
                logEntry.setTaskId(task.getId());
                logEntry.setItemId(item.getItemId());
                logEntry.setItemTitle(item.getTitle());
                logEntry.setFilterMode(task.getFilterMode());
                logEntry.setPassed(passed ? 1 : 0);
                logEntry.setReason(reason);
                logEntry.setNotified(0);
                filterLogMapper.insert(logEntry);

                if (passed) {
                    sendNotification(task, item);
                }
            }
        } catch (Exception e) {
            log.error("筛选和通知处理失败: taskId={}", task.getId(), e);
        }
    }

    private boolean conditionFilter(MonitorTask task, MonitorItem item) {
        if (task.getFilterPriceMin() != null && item.getPrice() != null
                && item.getPrice().compareTo(task.getFilterPriceMin()) < 0) return false;
        if (task.getFilterPriceMax() != null && item.getPrice() != null
                && item.getPrice().compareTo(task.getFilterPriceMax()) > 0) return false;

        if (StringUtils.hasText(task.getFilterKeywordsInclude()) && item.getTitle() != null) {
            String[] keywords = task.getFilterKeywordsInclude().split(",");
            for (String kw : keywords) {
                if (!item.getTitle().contains(kw.trim())) return false;
            }
        }

        if (StringUtils.hasText(task.getFilterKeywordsExclude()) && item.getTitle() != null) {
            String[] keywords = task.getFilterKeywordsExclude().split(",");
            for (String kw : keywords) {
                if (item.getTitle().contains(kw.trim())) return false;
            }
        }

        if (task.getFilterMinSellerCredit() != null && item.getSellerCredit() != null
                && item.getSellerCredit() < task.getFilterMinSellerCredit()) return false;

        return true;
    }

    static class AiFilterResult {
        boolean passed;
        String reason;
        AiFilterResult(boolean passed, String reason) {
            this.passed = passed;
            this.reason = reason;
        }
    }

    private AiFilterResult aiFilter(MonitorTask task, MonitorItem item) {
        String prompt = String.format(
            "你是一个闲鱼商品筛选助手。请根据用户设定的标准判断以下商品是否值得关注。\n\n" +
            "【用户标准】\n%s\n\n" +
            "【商品数据】\n" +
            "标题：%s\n" +
            "价格：%s元\n" +
            "卖家：%s\n\n" +
            "【返回格式】严格返回JSON，不要其他内容：\n" +
            "{\"passed\": true/false, \"reason\": \"简短理由\"}",
            task.getAiFilterPrompt() != null ? task.getAiFilterPrompt() : "",
            item.getTitle() != null ? item.getTitle() : "",
            item.getPrice() != null ? item.getPrice().toString() : "未知",
            item.getSellerName() != null ? item.getSellerName() : "未知"
        );

        try {
            String response = aiService.simpleChat(prompt);
            if (response != null) {
                response = response.trim();
                if (response.contains("\"passed\"")) {
                    boolean passed = response.contains("\"passed\": true") || response.contains("\"passed\":true");
                    String reason = "";
                    int reasonIdx = response.indexOf("\"reason\"");
                    if (reasonIdx > 0) {
                        int start = response.indexOf("\"", reasonIdx + 9);
                        int end = response.indexOf("\"", start + 1);
                        if (start > 0 && end > start) {
                            reason = response.substring(start + 1, end);
                        }
                    }
                    return new AiFilterResult(passed, reason);
                }
            }
            return new AiFilterResult(false, "AI返回格式异常");
        } catch (Exception e) {
            log.error("AI筛选调用失败, itemId={}", item.getItemId(), e);
            return new AiFilterResult(false, "AI调用失败: " + e.getMessage());
        }
    }

    private void sendNotification(MonitorTask task, MonitorItem item) {
        if (task.getNotifyEnabled() == null || task.getNotifyEnabled() != 1) return;

        boolean shouldNotify = false;
        if (task.getNotifyOnNew() != null && task.getNotifyOnNew() == 1) shouldNotify = true;
        if (task.getNotifyOnPriceDrop() != null && task.getNotifyOnPriceDrop() == 1
                && item.getPriceChanged() != null && item.getPriceChanged() == -1) shouldNotify = true;
        if (!shouldNotify) return;

        String title = "监控发现新目标 - " + task.getKeyword();
        String content;
        if (item.getPriceChanged() != null && item.getPriceChanged() == -1) {
            content = String.format(
                "商品 \"%s\" 降价了！当前售价 %s 元（降价前 %s 元）\n卖家：%s\n链接：%s",
                item.getTitle(), item.getPrice(), item.getLastPrice(), item.getSellerName(), item.getItemUrl()
            );
        } else {
            content = String.format(
                "商品 \"%s\" 当前售价 %s 元\n卖家：%s\n链接：%s",
                item.getTitle(), item.getPrice(), item.getSellerName(), item.getItemUrl()
            );
        }

        try {
            String contextKey = "monitor:" + task.getId();
            notificationService.emitEvent("monitor_alert", title, content, contextKey);
            log.info("已发送通知: taskId={}, itemId={}", task.getId(), item.getItemId());
        } catch (Exception e) {
            log.error("发送通知失败: taskId={}, itemId={}", task.getId(), item.getItemId(), e);
        }
    }
}
