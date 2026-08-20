package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class MonitorItemRespDTO {
    private Long id;
    private Long taskId;
    private String itemId;
    private String title;
    private BigDecimal price;
    private BigDecimal lastPrice;
    private Integer priceChanged;
    private String sellerId;
    private String sellerName;
    private Integer sellerCredit;
    private String imageUrl;
    private String itemUrl;
    private String publishTime;
    private String firstSeenAt;
    private String lastSeenAt;
    private Integer processed;
    private Integer filterPassed;
    private String filterReason;
}
