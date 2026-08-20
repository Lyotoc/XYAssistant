package com.feijimiao.xianyuassistant.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.feijimiao.xianyuassistant.entity.AsyncTask;
import com.feijimiao.xianyuassistant.mapper.AsyncTaskMapper;
import com.feijimiao.xianyuassistant.service.AsyncTaskService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.context.event.EventListener;
import org.springframework.boot.context.event.ApplicationReadyEvent;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
public class AsyncTaskServiceImpl implements AsyncTaskService {

    @Autowired
    private AsyncTaskMapper asyncTaskMapper;

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private String now() {
        return LocalDateTime.now().format(DT_FMT);
    }

    @Override
    public AsyncTask createTask(String taskType, String taskName, Long accountId, int total) {
        AsyncTask task = new AsyncTask();
        task.setTaskId(UUID.randomUUID().toString());
        task.setTaskType(taskType);
        task.setTaskName(taskName);
        task.setAccountId(accountId);
        task.setTotal(total);
        task.setPendingCount(total);
        task.setSuccessCount(0);
        task.setFailedCount(0);
        task.setStatus("running");
        task.setCreatedTime(now());
        task.setUpdatedTime(now());
        asyncTaskMapper.insert(task);
        log.info("创建异步任务: taskId={}, type={}, name={}, total={}", task.getTaskId(), taskType, taskName, total);
        return task;
    }

    @Override
    public AsyncTask getTask(String taskId) {
        LambdaQueryWrapper<AsyncTask> qw = new LambdaQueryWrapper<>();
        qw.eq(AsyncTask::getTaskId, taskId);
        return asyncTaskMapper.selectOne(qw);
    }

    @Override
    public AsyncTask getTaskById(Long id) {
        return asyncTaskMapper.selectById(id);
    }

    @Override
    public void updateProgress(String taskId, int successInc, int failedInc) {
        updateProgress(taskId, successInc, failedInc, null, null);
    }

    @Override
    public void updateProgress(String taskId, int successInc, int failedInc, String resultData, String errorMessage) {
        AsyncTask task = getTask(taskId);
        if (task == null) return;
        if (successInc > 0) task.setSuccessCount(task.getSuccessCount() + successInc);
        if (failedInc > 0) task.setFailedCount(task.getFailedCount() + failedInc);
        if (task.getPendingCount() != null && task.getPendingCount() > 0) {
            task.setPendingCount(task.getPendingCount() - successInc - failedInc);
        }
        if (resultData != null) task.setResultData(resultData);
        if (errorMessage != null) task.setErrorMessage(errorMessage);
        task.setUpdatedTime(now());
        asyncTaskMapper.updateById(task);
    }

    @Override
    public void completeTask(String taskId) {
        AsyncTask task = getTask(taskId);
        if (task == null) return;
        task.setStatus("completed");
        task.setPendingCount(0);
        task.setUpdatedTime(now());
        asyncTaskMapper.updateById(task);
        log.info("完成任务: taskId={}", taskId);
    }

    @Override
    public void failTask(String taskId, String errorMessage) {
        AsyncTask task = getTask(taskId);
        if (task == null) return;
        task.setStatus("failed");
        task.setErrorMessage(errorMessage);
        task.setUpdatedTime(now());
        asyncTaskMapper.updateById(task);
        log.warn("任务失败: taskId={}, error={}", taskId, errorMessage);
    }

    @Override
    public synchronized void updateSnapshot(String taskId, int successCount, int failedCount, int pendingCount,
                                            String status, String resultData, String errorMessage) {
        AsyncTask task = getTask(taskId);
        if (task == null) return;
        task.setSuccessCount(successCount);
        task.setFailedCount(failedCount);
        task.setPendingCount(Math.max(0, pendingCount));
        task.setStatus(status);
        task.setResultData(resultData);
        task.setErrorMessage(errorMessage);
        task.setUpdatedTime(now());
        asyncTaskMapper.updateById(task);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void markInterruptedPublishTasks() {
        LambdaQueryWrapper<AsyncTask> query = new LambdaQueryWrapper<>();
        query.eq(AsyncTask::getStatus, "running")
                .in(AsyncTask::getTaskType, "batch_publish", "batch_publish_draft", "publish_draft",
                        "publish_opportunity");
        for (AsyncTask task : asyncTaskMapper.selectList(query)) {
            task.setStatus("interrupted");
            task.setErrorMessage("服务重启，任务执行已中断");
            task.setUpdatedTime(now());
            asyncTaskMapper.updateById(task);
        }
    }

    @Override
    public Map<String, Object> listTasks(String taskType, String status, int pageNum, int pageSize) {
        Page<AsyncTask> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<AsyncTask> qw = new LambdaQueryWrapper<>();
        if (taskType != null && !taskType.isBlank()) {
            qw.eq(AsyncTask::getTaskType, taskType);
        }
        if (status != null && !status.isBlank()) {
            qw.eq(AsyncTask::getStatus, status);
        }
        qw.orderByDesc(AsyncTask::getCreatedTime);
        Page<AsyncTask> result = asyncTaskMapper.selectPage(page, qw);
        Map<String, Object> map = new HashMap<>();
        map.put("list", result.getRecords());
        map.put("total", result.getTotal());
        map.put("pageNum", pageNum);
        map.put("pageSize", pageSize);
        return map;
    }

    @Override
    public void deleteTask(Long id) {
        asyncTaskMapper.deleteById(id);
    }
}
