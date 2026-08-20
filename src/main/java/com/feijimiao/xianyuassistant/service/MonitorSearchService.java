package com.feijimiao.xianyuassistant.service;

import java.util.List;
import java.util.Map;

public interface MonitorSearchService {
    List<Map<String, Object>> searchItems(String keyword, Double priceMin, Double priceMax,
                                           Integer publishDays, Integer pageSize,
                                           Long accountId, String cookie);
}
