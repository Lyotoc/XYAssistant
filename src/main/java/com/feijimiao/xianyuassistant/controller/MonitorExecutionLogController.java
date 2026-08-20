package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.MonitorExecutionLogDTO;
import com.feijimiao.xianyuassistant.controller.dto.MonitorExecutionLogListRespDTO;
import com.feijimiao.xianyuassistant.entity.MonitorExecutionLog;
import com.feijimiao.xianyuassistant.mapper.MonitorExecutionLogMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/monitor/execution-log")
@CrossOrigin(origins = "*")
public class MonitorExecutionLogController {

    @Autowired
    private MonitorExecutionLogMapper execLogMapper;

    @GetMapping("/list")
    public ResultObject<MonitorExecutionLogListRespDTO> listExecutionLogs(
            @RequestParam(required = false) Long taskId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        try {
            int offset = (page - 1) * size;
            List<MonitorExecutionLog> logs = execLogMapper.findByTaskId(taskId, offset, size);
            int total = execLogMapper.countByTaskId(taskId);

            List<MonitorExecutionLogDTO> list = new ArrayList<>();
            for (MonitorExecutionLog logEntry : logs) {
                MonitorExecutionLogDTO dto = new MonitorExecutionLogDTO();
                dto.setId(logEntry.getId());
                dto.setTaskId(logEntry.getTaskId());
                dto.setAccountId(logEntry.getAccountId());
                dto.setStatus(logEntry.getStatus());
                dto.setItemsFound(logEntry.getItemsFound());
                dto.setItemsNew(logEntry.getItemsNew());
                dto.setItemsUpdated(logEntry.getItemsUpdated());
                dto.setDurationMs(logEntry.getDurationMs());
                dto.setError(logEntry.getError());
                dto.setStartedAt(logEntry.getStartedAt());
                dto.setFinishedAt(logEntry.getFinishedAt());
                dto.setCreatedAt(logEntry.getCreatedAt());
                list.add(dto);
            }

            MonitorExecutionLogListRespDTO resp = new MonitorExecutionLogListRespDTO();
            resp.setList(list);
            resp.setTotal(total);
            resp.setPage(page);
            resp.setSize(size);
            return ResultObject.success(resp);
        } catch (Exception e) {
            log.error("查询执行日志失败", e);
            return ResultObject.failed("查询执行日志失败: " + e.getMessage());
        }
    }
}
