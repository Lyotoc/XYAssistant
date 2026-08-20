package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class MonitorTaskRespDTO {
    private Long id;
    private Long accountId;
    private String keyword;
    private BigDecimal priceMin;
    private BigDecimal priceMax;
    private Integer publishDays;
    private Integer intervalMinutes;
    private Integer enabled;
    private Long categoryId;
    private String categoryName;
    private Long fallbackAccountId;
    private Integer useProxy;
    private String proxyUrl;
    private Integer filterMode;
    private BigDecimal filterPriceMin;
    private BigDecimal filterPriceMax;
    private String filterKeywordsInclude;
    private String filterKeywordsExclude;
    private Integer filterMinSellerCredit;
    private String filterLocationPref;
    private String aiFilterPrompt;
    private Integer notifyEnabled;
    private Integer notifyOnNew;
    private Integer notifyOnPriceDrop;
    private String notifyChannelIds;
    private String lastRunAt;
    private String lastError;
    private String createdAt;
    private String updatedAt;
}
