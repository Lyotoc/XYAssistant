package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class PriceHistoryDTO {
    private Long id;
    private BigDecimal oldPrice;
    private BigDecimal newPrice;
    private String recordedAt;
}
