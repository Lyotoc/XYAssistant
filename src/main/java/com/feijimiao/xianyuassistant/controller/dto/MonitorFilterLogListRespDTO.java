package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.util.List;

@Data
public class MonitorFilterLogListRespDTO {
    private List<MonitorFilterLogDTO> list;
    private int total;
    private int page;
    private int size;
}
