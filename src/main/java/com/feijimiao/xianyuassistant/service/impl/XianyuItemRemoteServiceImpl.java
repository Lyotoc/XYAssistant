package com.feijimiao.xianyuassistant.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.feijimiao.xianyuassistant.service.XianyuItemRemoteService;
import com.feijimiao.xianyuassistant.utils.XianyuApiUtils;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 闲鱼商品操作 MTOP 客户端。接口及版本来自网页端抓包。
 */
@Service
public class XianyuItemRemoteServiceImpl implements XianyuItemRemoteService {

    private static final String ITEM_PAGE_SPM = "a21ybx.item.0.0";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public RemoteItemOperationResult offShelf(String xyGoodsId, String cookie) {
        return call("mtop.taobao.idle.item.downshelf", "2.0", xyGoodsId, cookie, true);
    }

    @Override
    public RemoteItemOperationResult delete(String xyGoodsId, String cookie) {
        return call("com.taobao.idle.item.delete", "1.1", xyGoodsId, cookie, false);
    }

    private RemoteItemOperationResult call(String apiName, String apiVersion, String xyGoodsId,
                                           String cookie, boolean requireDataSuccess) {
        Map<String, Object> data = new HashMap<>();
        data.put("itemId", xyGoodsId);

        String response = invokeApi(apiName, apiVersion, data, cookie);
        if (response == null || response.isBlank()) {
            return RemoteItemOperationResult.failed("请求闲鱼接口失败，未收到响应");
        }
        try {
            Map<String, Object> responseMap = objectMapper.readValue(
                    response, new TypeReference<Map<String, Object>>() { });
            if (!apiName.equals(responseMap.get("api")) || !apiVersion.equals(String.valueOf(responseMap.get("v")))) {
                return RemoteItemOperationResult.failed("闲鱼返回了不匹配的接口响应");
            }

            Object retValue = responseMap.get("ret");
            if (!(retValue instanceof List<?> ret) || ret.isEmpty() || !(ret.get(0) instanceof String firstRet)) {
                return RemoteItemOperationResult.failed("闲鱼响应缺少业务状态");
            }
            if (!firstRet.startsWith("SUCCESS::")) {
                return RemoteItemOperationResult.failed(firstRet);
            }

            Object dataValue = responseMap.get("data");
            if (!(dataValue instanceof Map<?, ?> responseData)) {
                return RemoteItemOperationResult.failed("闲鱼响应缺少业务数据");
            }
            if (requireDataSuccess && !Boolean.TRUE.equals(responseData.get("success"))) {
                return RemoteItemOperationResult.failed(dataError(responseData, "闲鱼未确认商品下架成功"));
            }
            if (!requireDataSuccess && responseData.containsKey("success")
                    && !Boolean.TRUE.equals(responseData.get("success"))) {
                return RemoteItemOperationResult.failed(dataError(responseData, "闲鱼未确认商品删除成功"));
            }
        } catch (Exception e) {
            return RemoteItemOperationResult.failed("解析闲鱼响应失败: " + e.getMessage());
        }
        return RemoteItemOperationResult.succeeded();
    }

    protected String invokeApi(String apiName, String apiVersion, Map<String, Object> data, String cookie) {
        return XianyuApiUtils.callApi(apiName, data, cookie, ITEM_PAGE_SPM, null, apiVersion);
    }

    private String dataError(Map<?, ?> data, String fallback) {
        for (String key : List.of("errorMessage", "errorMsg", "message", "msg")) {
            Object value = data.get(key);
            if (value != null && !String.valueOf(value).isBlank()) {
                return String.valueOf(value);
            }
        }
        return fallback;
    }
}
