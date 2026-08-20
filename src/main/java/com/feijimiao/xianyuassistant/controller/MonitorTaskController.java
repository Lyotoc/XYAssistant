package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.MonitorTaskReqDTO;
import com.feijimiao.xianyuassistant.service.MonitorTaskService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/monitor/task")
@CrossOrigin(origins = "*")
public class MonitorTaskController {

    @Autowired
    private MonitorTaskService monitorTaskService;

    @PostMapping("/save")
    public ResultObject<Long> saveTask(@RequestBody MonitorTaskReqDTO reqDTO) {
        try {
            log.info("保存监控任务: keyword={}", reqDTO.getKeyword());
            return monitorTaskService.saveTask(reqDTO);
        } catch (Exception e) {
            log.error("保存监控任务失败", e);
            return ResultObject.failed("保存监控任务失败: " + e.getMessage());
        }
    }

    @DeleteMapping("/{id}")
    public ResultObject<Boolean> deleteTask(@PathVariable Long id) {
        try {
            log.info("删除监控任务: id={}", id);
            return monitorTaskService.deleteTask(id);
        } catch (Exception e) {
            log.error("删除监控任务失败", e);
            return ResultObject.failed("删除监控任务失败: " + e.getMessage());
        }
    }

    @GetMapping("/list")
    public ResultObject<?> listTasks(
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        try {
            return monitorTaskService.listTasks(accountId, categoryId, enabled, page, size);
        } catch (Exception e) {
            log.error("查询监控任务列表失败", e);
            return ResultObject.failed("查询监控任务列表失败: " + e.getMessage());
        }
    }

    @PostMapping("/{id}/toggle")
    public ResultObject<Boolean> toggleTask(@PathVariable Long id, @RequestParam Boolean enabled) {
        try {
            log.info("启停监控任务: id={}, enabled={}", id, enabled);
            return monitorTaskService.toggleTask(id, enabled);
        } catch (Exception e) {
            log.error("启停监控任务失败", e);
            return ResultObject.failed("启停监控任务失败: " + e.getMessage());
        }
    }

    @GetMapping("/{id}")
    public ResultObject<?> getTask(@PathVariable Long id) {
        try {
            return monitorTaskService.getTask(id);
        } catch (Exception e) {
            log.error("查询监控任务失败", e);
            return ResultObject.failed("查询监控任务失败: " + e.getMessage());
        }
    }
}
