package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.RateRecordListRespDTO;
import com.feijimiao.xianyuassistant.controller.dto.RateRecordReqDTO;
import com.feijimiao.xianyuassistant.service.RateService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * 评价控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/rate")
@CrossOrigin(origins = "*")
public class RateController {
    
    @Autowired
    private RateService rateService;
    
    /**
     * 获取评价记录列表
     *
     * @param reqDTO 请求参数
     * @return 评价记录列表
     */
    @PostMapping("/list")
    public ResultObject<RateRecordListRespDTO> getRateRecords(@RequestBody RateRecordReqDTO reqDTO) {
        try {
            log.info("获取评价记录列表请求: accountId={}, pageNum={}, pageSize={}",
                    reqDTO.getAccountId(), reqDTO.getPageNum(), reqDTO.getPageSize());
            return rateService.getRateRecords(reqDTO);
        } catch (Exception e) {
            log.error("获取评价记录列表失败", e);
            return ResultObject.failed("获取评价记录列表失败: " + e.getMessage());
        }
    }
    
    /**
     * 手动触发评价
     *
     * @param reqDTO 请求参数
     * @return 是否成功
     */
    @PostMapping("/manual")
    public ResultObject<Boolean> manualRate(@RequestBody RateRecordReqDTO reqDTO) {
        try {
            log.info("手动触发评价请求: accountId={}, orderId={}",
                    reqDTO.getAccountId(), reqDTO.getOrderId());
            return rateService.manualRate(reqDTO);
        } catch (Exception e) {
            log.error("手动触发评价失败", e);
            return ResultObject.failed("手动触发评价失败: " + e.getMessage());
        }
    }
    
    /**
     * 获取评价统计信息
     *
     * @return 统计信息
     */
    @GetMapping("/stats")
    public ResultObject<Map<String, Object>> getRateStats() {
        try {
            Map<String, Object> stats = new HashMap<>();
            stats.put("pendingCount", rateService.getPendingRateCount());
            return ResultObject.success(stats);
        } catch (Exception e) {
            log.error("获取评价统计信息失败", e);
            return ResultObject.failed("获取评价统计信息失败: " + e.getMessage());
        }
    }
}