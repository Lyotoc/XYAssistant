package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.util.List;

@Data
public class MonitorExecutionLogListRespDTO {
    private List<MonitorExecutionLogDTO> list;
    private int total;
    private int page;
    private int size;
}
