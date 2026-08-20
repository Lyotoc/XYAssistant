package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.entity.AsyncTask;

import java.util.Map;

public interface AsyncTaskService {

    AsyncTask createTask(String taskType, String taskName, Long accountId, int total);

    AsyncTask getTask(String taskId);

    AsyncTask getTaskById(Long id);

    void updateProgress(String taskId, int successInc, int failedInc);

    void updateProgress(String taskId, int successInc, int failedInc, String resultData, String errorMessage);

    void completeTask(String taskId);

    void failTask(String taskId, String errorMessage);

    void updateSnapshot(String taskId, int successCount, int failedCount, int pendingCount,
                        String status, String resultData, String errorMessage);

    Map<String, Object> listTasks(String taskType, String status, int pageNum, int pageSize);

    void deleteTask(Long id);
}
