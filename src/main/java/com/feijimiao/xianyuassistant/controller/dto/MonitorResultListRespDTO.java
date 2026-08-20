package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.util.List;

@Data
public class MonitorResultListRespDTO {
    private List<MonitorItemRespDTO> records;
    private int total;
    private int page;
    private int size;
}
