package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.MonitorStatsRespDTO;
import com.feijimiao.xianyuassistant.mapper.MonitorExecutionLogMapper;
import com.feijimiao.xianyuassistant.mapper.MonitorItemMapper;
import com.feijimiao.xianyuassistant.mapper.MonitorTaskMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/monitor/stats")
@CrossOrigin(origins = "*")
public class MonitorStatsController {

    @Autowired
    private MonitorTaskMapper taskMapper;

    @Autowired
    private MonitorItemMapper itemMapper;

    @Autowired
    private MonitorExecutionLogMapper execLogMapper;

    @GetMapping
    public ResultObject<MonitorStatsRespDTO> getStats() {
        try {
            MonitorStatsRespDTO stats = new MonitorStatsRespDTO();
            stats.setTotalTasks(taskMapper.countTotal());
            stats.setEnabledTasks(taskMapper.countEnabled());
            stats.setTodayScans(execLogMapper.countTodayExecutions());
            stats.setTodayNewItems(itemMapper.countTodayNew());
            stats.setTodayPriceDrops(itemMapper.countTodayPriceDrops());
            return ResultObject.success(stats);
        } catch (Exception e) {
            log.error("查询统计概览失败", e);
            return ResultObject.failed("查询统计概览失败: " + e.getMessage());
        }
    }
}
