package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

@Data
public class MonitorStatsRespDTO {
    private int totalTasks;
    private int enabledTasks;
    private int todayScans;
    private int todayNewItems;
    private int todayPriceDrops;
}
