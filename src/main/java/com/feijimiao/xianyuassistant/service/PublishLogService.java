package com.feijimiao.xianyuassistant.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.feijimiao.xianyuassistant.entity.PublishLog;
import com.feijimiao.xianyuassistant.mapper.PublishLogMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 发布日志服务
 */
@Slf4j
@Service
public class PublishLogService {

    @Autowired
    private PublishLogMapper publishLogMapper;

    private static final DateTimeFormatter DATETIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private String getCurrentTimeString() {
        return LocalDateTime.now().format(DATETIME_FORMATTER);
    }

    /**
     * 创建发布日志
     */
    public PublishLog createLog(Long accountId, String title, String status) {
        PublishLog publishLog = new PublishLog();
        publishLog.setAccountId(accountId);
        publishLog.setTitle(title);
        publishLog.setStatus(status);
        publishLog.setCreatedTime(getCurrentTimeString());
        publishLog.setUpdatedTime(getCurrentTimeString());
        publishLogMapper.insert(publishLog);
        log.info("创建发布日志: id={}, accountId={}, title={}, status={}", publishLog.getId(), accountId, title, status);
        return publishLog;
    }

    /**
     * 更新发布日志
     */
    public void updateLog(Long logId, String status, String itemUrl, String itemId, String errorMessage, String screenshot) {
        PublishLog publishLog = publishLogMapper.selectById(logId);
        if (publishLog == null) {
            log.warn("发布日志不存在: logId={}", logId);
            return;
        }

        publishLog.setStatus(status);
        if (itemUrl != null) {
            publishLog.setItemUrl(itemUrl);
        }
        if (itemId != null) {
            publishLog.setItemId(itemId);
        }
        if (errorMessage != null) {
            publishLog.setErrorMessage(errorMessage);
        }
        if (screenshot != null) {
            publishLog.setScreenshot(screenshot);
        }
        publishLog.setUpdatedTime(getCurrentTimeString());
        publishLogMapper.updateById(publishLog);
        log.info("更新发布日志: logId={}, status={}", logId, status);
    }

    /**
     * 更新发布日志的地址信息
     */
    public void updateLogAddress(Long logId, String resolvedAddress) {
        PublishLog publishLog = publishLogMapper.selectById(logId);
        if (publishLog == null) {
            log.warn("发布日志不存在: logId={}", logId);
            return;
        }

        publishLog.setResolvedAddress(resolvedAddress);
        publishLog.setUpdatedTime(getCurrentTimeString());
        publishLogMapper.updateById(publishLog);
    }

    /**
     * 分页查询发布日志
     */
    public IPage<PublishLog> listLogs(Long accountId, String status, int page, int pageSize) {
        LambdaQueryWrapper<PublishLog> queryWrapper = new LambdaQueryWrapper<>();

        if (accountId != null) {
            queryWrapper.eq(PublishLog::getAccountId, accountId);
        }
        if (status != null && !status.isEmpty()) {
            queryWrapper.eq(PublishLog::getStatus, status);
        }

        queryWrapper.orderByDesc(PublishLog::getCreatedTime);

        Page<PublishLog> pageParam = new Page<>(page, pageSize);
        return publishLogMapper.selectPage(pageParam, queryWrapper);
    }

    /**
     * 清空发布日志
     */
    public void clearLogs() {
        publishLogMapper.delete(null);
        log.info("已清空所有发布日志");
    }
}
