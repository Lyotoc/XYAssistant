package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.entity.MonitorTask;

public interface MonitorExecuteService {
    void executeTask(MonitorTask task);
    void triggerNow(Long taskId);
}
