package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.service.XianyuMtopClient;
import com.feijimiao.xianyuassistant.utils.XianyuApiUtils;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class XianyuMtopClientImpl implements XianyuMtopClient {
    @Override
    public String call(String api, String version, Map<String, Object> data, String cookie) {
        return XianyuApiUtils.callApi(api, data, cookie, null, null, version);
    }

    @Override
    public String call(String api, String version, Map<String, Object> data, String cookie,
                       String spmCnt, String spmPre) {
        return XianyuApiUtils.callApi(api, data, cookie, spmCnt, spmPre, version);
    }
}
