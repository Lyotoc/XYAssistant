package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.service.MonitorSearchService;
import com.feijimiao.xianyuassistant.utils.XianyuApiCallUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;

@Slf4j
@Service
public class MonitorSearchServiceImpl implements MonitorSearchService {

    @Autowired
    private XianyuApiCallUtils xianyuApiCallUtils;

    @Override
    public List<Map<String, Object>> searchItems(String keyword, Double priceMin, Double priceMax,
                                                  Integer publishDays, Integer pageSize,
                                                  Long accountId, String cookie) {
        try {
            Map<String, Object> dataMap = new HashMap<>();
            dataMap.put("keyword", keyword);
            dataMap.put("pageSize", pageSize != null ? pageSize : 20);
            if (priceMin != null) dataMap.put("priceMin", priceMin);
            if (priceMax != null) dataMap.put("priceMax", priceMax);
            if (publishDays != null) dataMap.put("publishDays", publishDays);

            XianyuApiCallUtils.ApiCallResult result = xianyuApiCallUtils.callApiWithRetry(
                accountId, "mtop.idle.search.items", dataMap, cookie);

            if (result != null && result.isSuccess() && result.getResponse() != null) {
                Map<String, Object> respData = result.extractData();
                if (respData != null) {
                    Object itemsObj = respData.get("items");
                    if (itemsObj instanceof List) {
                        return (List<Map<String, Object>>) itemsObj;
                    }
                    List<Map<String, Object>> items = new ArrayList<>();
                    items.add(respData);
                    return items;
                }
            }
            log.warn("搜索商品失败: keyword={}, error={}", keyword, result != null ? result.getErrorMessage() : "unknown");
            return Collections.emptyList();
        } catch (Exception e) {
            log.error("搜索商品异常: keyword={}", keyword, e);
            return Collections.emptyList();
        }
    }
}
