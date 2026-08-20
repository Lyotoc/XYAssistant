package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.entity.MonitorTask;
import com.feijimiao.xianyuassistant.mapper.MonitorTaskMapper;
import com.feijimiao.xianyuassistant.service.MonitorExecuteService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

@Slf4j
@Service
public class MonitorScheduler {

    @Autowired
    private MonitorTaskMapper taskMapper;

    @Autowired
    private MonitorExecuteService monitorExecuteService;

    private volatile boolean running = false;

    @Scheduled(fixedRate = 60000)
    public void checkAndExecuteTasks() {
        if (running) return;
        running = true;
        try {
            List<MonitorTask> tasks = taskMapper.findEnabled();
            for (MonitorTask task : tasks) {
                if (shouldExecute(task)) {
                    monitorExecuteService.executeTask(task);
                }
            }
        } catch (Exception e) {
            log.error("检查任务执行时出错", e);
        } finally {
            running = false;
        }
    }

    private boolean shouldExecute(MonitorTask task) {
        if (task.getLastRunAt() == null || task.getLastRunAt().isEmpty()) return true;
        try {
            long intervalMs = task.getIntervalMinutes() != null ? task.getIntervalMinutes() * 60 * 1000L : 30 * 60 * 1000L;
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            Date lastRun = sdf.parse(task.getLastRunAt());
            long elapsed = System.currentTimeMillis() - lastRun.getTime();
            return elapsed >= intervalMs;
        } catch (Exception e) {
            return true;
        }
    }
}
