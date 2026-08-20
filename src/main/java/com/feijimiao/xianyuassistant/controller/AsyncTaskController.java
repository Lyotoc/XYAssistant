package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.entity.AsyncTask;
import com.feijimiao.xianyuassistant.service.AsyncTaskService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/tasks")
@CrossOrigin(origins = "*")
public class AsyncTaskController {

    @Autowired
    private AsyncTaskService asyncTaskService;

    @GetMapping("/list")
    public ResultObject<Map<String, Object>> listTasks(
            @RequestParam(required = false) String taskType,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        try {
            Map<String, Object> result = asyncTaskService.listTasks(taskType, status, pageNum, pageSize);
            return ResultObject.success(result);
        } catch (Exception e) {
            log.error("查询任务列表失败", e);
            return ResultObject.failed("查询失败: " + e.getMessage());
        }
    }

    @GetMapping("/{taskId}")
    public ResultObject<AsyncTask> getTask(@PathVariable String taskId) {
        try {
            AsyncTask task = asyncTaskService.getTask(taskId);
            if (task == null) {
                return ResultObject.failed("任务不存在");
            }
            return ResultObject.success(task);
        } catch (Exception e) {
            log.error("查询任务详情失败: taskId={}", taskId, e);
            return ResultObject.failed("查询失败: " + e.getMessage());
        }
    }

    @DeleteMapping("/{id}")
    public ResultObject<Void> deleteTask(@PathVariable Long id) {
        try {
            asyncTaskService.deleteTask(id);
            return ResultObject.success(null, "删除成功");
        } catch (Exception e) {
            log.error("删除任务失败: id={}", id, e);
            return ResultObject.failed("删除失败: " + e.getMessage());
        }
    }
}
