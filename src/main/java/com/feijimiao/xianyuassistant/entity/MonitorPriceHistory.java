package com.feijimiao.xianyuassistant.entity;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class MonitorPriceHistory {
    private Long id;
    private String itemId;
    private Long taskId;
    private BigDecimal oldPrice;
    private BigDecimal newPrice;
    private String recordedAt;
}
