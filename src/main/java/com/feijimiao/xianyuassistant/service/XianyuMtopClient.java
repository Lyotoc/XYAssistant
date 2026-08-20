package com.feijimiao.xianyuassistant.service;

import java.util.Map;

/**
 * 可替换的 MTop 调用边界，生产实现复用 XianyuApiUtils，测试不接触真实账号。
 */
public interface XianyuMtopClient {
    String call(String api, String version, Map<String, Object> data, String cookie);

    default String call(String api, String version, Map<String, Object> data, String cookie,
                        String spmCnt, String spmPre) {
        return call(api, version, data, cookie);
    }
}
