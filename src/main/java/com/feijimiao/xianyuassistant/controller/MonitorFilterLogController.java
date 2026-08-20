package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.MonitorFilterLogDTO;
import com.feijimiao.xianyuassistant.controller.dto.MonitorFilterLogListRespDTO;
import com.feijimiao.xianyuassistant.entity.MonitorFilterLog;
import com.feijimiao.xianyuassistant.mapper.MonitorFilterLogMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/monitor/filter-log")
@CrossOrigin(origins = "*")
public class MonitorFilterLogController {

    @Autowired
    private MonitorFilterLogMapper filterLogMapper;

    @GetMapping("/list")
    public ResultObject<MonitorFilterLogListRespDTO> listFilterLogs(
            @RequestParam(required = false) Long taskId,
            @RequestParam(required = false) Boolean passed,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        try {
            int offset = (page - 1) * size;
            List<MonitorFilterLog> logs;
            int total;

            if (passed != null) {
                logs = filterLogMapper.findByTaskIdAndPassed(taskId, passed ? 1 : 0, offset, size);
                total = filterLogMapper.countByTaskIdAndPassed(taskId, passed ? 1 : 0);
            } else {
                logs = filterLogMapper.findByTaskId(taskId, offset, size);
                total = filterLogMapper.countByTaskId(taskId);
            }

            List<MonitorFilterLogDTO> list = new ArrayList<>();
            for (MonitorFilterLog logEntry : logs) {
                MonitorFilterLogDTO dto = new MonitorFilterLogDTO();
                dto.setId(logEntry.getId());
                dto.setTaskId(logEntry.getTaskId());
                dto.setItemId(logEntry.getItemId());
                dto.setItemTitle(logEntry.getItemTitle());
                dto.setFilterMode(logEntry.getFilterMode());
                dto.setPassed(logEntry.getPassed());
                dto.setReason(logEntry.getReason());
                dto.setNotified(logEntry.getNotified());
                dto.setCreatedAt(logEntry.getCreatedAt());
                list.add(dto);
            }

            MonitorFilterLogListRespDTO resp = new MonitorFilterLogListRespDTO();
            resp.setList(list);
            resp.setTotal(total);
            resp.setPage(page);
            resp.setSize(size);
            return ResultObject.success(resp);
        } catch (Exception e) {
            log.error("查询筛选日志失败", e);
            return ResultObject.failed("查询筛选日志失败: " + e.getMessage());
        }
    }
}
