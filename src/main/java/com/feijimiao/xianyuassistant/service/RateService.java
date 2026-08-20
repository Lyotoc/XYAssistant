package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.RateRecordListRespDTO;
import com.feijimiao.xianyuassistant.controller.dto.RateRecordReqDTO;

import java.util.List;

/**
 * 评价服务接口
 */
public interface RateService {
    
    /**
     * 获取评价记录列表
     *
     * @param reqDTO 请求参数
     * @return 评价记录列表
     */
    ResultObject<RateRecordListRespDTO> getRateRecords(RateRecordReqDTO reqDTO);
    
    /**
     * 手动触发评价
     *
     * @param reqDTO 请求参数
     * @return 是否成功
     */
    ResultObject<Boolean> manualRate(RateRecordReqDTO reqDTO);
    
    /**
     * 执行自动评价任务
     */
    void executeAutoRateTask();
    
    /**
     * 获取待评价记录数量
     *
     * @return 待评价数量
     */
    int getPendingRateCount();
}