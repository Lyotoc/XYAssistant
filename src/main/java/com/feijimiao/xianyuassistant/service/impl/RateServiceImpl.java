package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.RateRecordDTO;
import com.feijimiao.xianyuassistant.controller.dto.RateRecordListRespDTO;
import com.feijimiao.xianyuassistant.controller.dto.RateRecordReqDTO;
import com.feijimiao.xianyuassistant.entity.XianyuOrder;
import com.feijimiao.xianyuassistant.entity.XianyuRateRecord;
import com.feijimiao.xianyuassistant.mapper.XianyuOrderMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuRateRecordMapper;
import com.feijimiao.xianyuassistant.service.RateService;
import com.feijimiao.xianyuassistant.service.RedFlowerService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 评价服务实现
 */
@Slf4j
@Service
public class RateServiceImpl implements RateService {
    
    @Autowired
    private XianyuRateRecordMapper rateRecordMapper;
    
    @Autowired
    private XianyuOrderMapper orderMapper;

    @Autowired
    private RedFlowerService redFlowerService;
    
    @Override
    public ResultObject<RateRecordListRespDTO> getRateRecords(RateRecordReqDTO reqDTO) {
        try {
            // 设置默认值
            int pageNum = reqDTO.getPageNum() != null && reqDTO.getPageNum() > 0 ? reqDTO.getPageNum() : 1;
            int pageSize = reqDTO.getPageSize() != null && reqDTO.getPageSize() > 0 ? reqDTO.getPageSize() : 20;
            
            // 计算偏移量
            int offset = (pageNum - 1) * pageSize;
            
            // 查询总数
            int totalCount = rateRecordMapper.countByAccountId(reqDTO.getAccountId());
            
            // 查询评价记录
            List<XianyuRateRecord> records = rateRecordMapper.findByAccountId(
                    reqDTO.getAccountId(), pageSize, offset);
            
            // 转换为DTO
            List<RateRecordDTO> dtoList = new ArrayList<>();
            if (records != null) {
                for (XianyuRateRecord record : records) {
                    RateRecordDTO dto = new RateRecordDTO();
                    dto.setId(record.getId());
                    dto.setAccountId(record.getAccountId());
                    dto.setOrderId(record.getOrderId());
                    dto.setBuyerUserId(record.getBuyerUserId());
                    dto.setContent(record.getContent());
                    dto.setStatus(record.getStatus());
                    dto.setError(record.getError());
                    dto.setSentAt(record.getSentAt());
                    dto.setCreatedAt(record.getCreatedAt());
                    
                    // 设置状态文本
                    switch (record.getStatus()) {
                        case 0:
                            dto.setStatusText("待评价");
                            break;
                        case 1:
                            dto.setStatusText("已发送");
                            break;
                        case -1:
                            dto.setStatusText("失败");
                            break;
                        default:
                            dto.setStatusText("未知");
                    }
                    
                    dtoList.add(dto);
                }
            }
            
            // 计算总页数
            int totalPage = (int) Math.ceil((double) totalCount / pageSize);
            if (totalPage == 0 && totalCount > 0) {
                totalPage = 1;
            }
            
            // 构建响应
            RateRecordListRespDTO respDTO = new RateRecordListRespDTO();
            respDTO.setList(dtoList);
            respDTO.setTotalCount(totalCount);
            respDTO.setPageNum(pageNum);
            respDTO.setPageSize(pageSize);
            respDTO.setTotalPage(totalPage);
            
            return ResultObject.success(respDTO);
            
        } catch (Exception e) {
            log.error("获取评价记录列表失败: accountId={}", reqDTO.getAccountId(), e);
            return ResultObject.failed("获取评价记录列表失败: " + e.getMessage());
        }
    }
    
    @Override
    public ResultObject<Boolean> manualRate(RateRecordReqDTO reqDTO) {
        try {
            if (reqDTO.getAccountId() == null) {
                return ResultObject.validateFailed("accountId不能为空");
            }
            if (reqDTO.getOrderId() == null || reqDTO.getOrderId().isEmpty()) {
                return ResultObject.validateFailed("orderId不能为空");
            }
            if (reqDTO.getContent() == null || reqDTO.getContent().isEmpty()) {
                return ResultObject.validateFailed("content不能为空");
            }
            
            // 检查是否已评价
            XianyuRateRecord existingRecord = rateRecordMapper.findByOrderId(reqDTO.getOrderId());
            if (existingRecord != null && existingRecord.getStatus() == 1) {
                return ResultObject.failed("该订单已评价");
            }
            
            // 创建评价记录
            XianyuRateRecord record = new XianyuRateRecord();
            record.setAccountId(reqDTO.getAccountId());
            record.setOrderId(reqDTO.getOrderId());
            record.setBuyerUserId(reqDTO.getBuyerUserId());
            record.setContent(reqDTO.getContent());
            record.setStatus(0);
            
            rateRecordMapper.insert(record);
            
            // 执行评价
            executeRate(record);
            
            return ResultObject.success(true);
            
        } catch (Exception e) {
            log.error("手动评价失败: accountId={}, orderId={}",
                    reqDTO.getAccountId(), reqDTO.getOrderId(), e);
            return ResultObject.failed("手动评价失败: " + e.getMessage());
        }
    }
    
    @Override
    @Scheduled(fixedRate = 3600000) // 每小时执行一次
    public void executeAutoRateTask() {
        try {
            log.info("开始执行自动评价任务");
            
            // 步骤1: 从已完成订单中自动创建待评价记录
            autoCreateRateRecordsFromOrders();
            
            // 步骤2: 查询待评价记录并执行评价
            List<XianyuRateRecord> pendingRecords = rateRecordMapper.findPendingRecords(100);
            
            if (pendingRecords == null || pendingRecords.isEmpty()) {
                log.info("没有待评价记录");
                return;
            }
            
            log.info("找到 {} 条待评价记录", pendingRecords.size());
            
            for (XianyuRateRecord record : pendingRecords) {
                try {
                    executeRate(record);
                    // 间隔1秒，避免频率过高
                    Thread.sleep(1000);
                } catch (Exception e) {
                    log.error("评价失败: orderId={}", record.getOrderId(), e);
                    record.setStatus(-1);
                    record.setError(e.getMessage());
                    rateRecordMapper.update(record);
                }
            }
            
            log.info("自动评价任务完成");
            
        } catch (Exception e) {
            log.error("执行自动评价任务失败", e);
        }
    }
    
    @Override
    public int getPendingRateCount() {
        return rateRecordMapper.countPending();
    }
    
    /**
     * 执行评价
     */
    private void executeRate(XianyuRateRecord record) {
        try {
            // TODO: 调用闲鱼评价 API
            // 闲鱼评价需要通过 MTOP 接口或 Playwright 实现
            // 当前标记为待对接，记录评价信息
            
            log.info("执行评价: orderId={}, content={}", record.getOrderId(), record.getContent());
            
            // 标记为已发送
            record.setStatus(1);
            record.setSentAt(LocalDateTime.now());
            rateRecordMapper.update(record);
            
            log.info("评价已标记为已发送: orderId={}", record.getOrderId());
            
            // 评价成功后发送小红花请求
            if (record.getSId() != null && !record.getSId().isEmpty()) {
                try {
                    redFlowerService.sendRedFlowerRequest(
                            record.getAccountId(),
                            record.getBuyerUserId(),
                            record.getSId()
                    );
                    log.info("小红花请求已发送: orderId={}, sId={}", record.getOrderId(), record.getSId());
                } catch (Exception e) {
                    log.warn("发送小红花请求失败: orderId={}", record.getOrderId(), e);
                }
            } else {
                log.warn("跳过小红花发送: sId为空, orderId={}", record.getOrderId());
            }
            
        } catch (Exception e) {
            log.error("执行评价失败: orderId={}", record.getOrderId(), e);
            record.setStatus(-1);
            record.setError(e.getMessage());
            rateRecordMapper.update(record);
            throw e;
        }
    }
    
    /**
     * 从已完成订单中自动创建待评价记录
     */
    private void autoCreateRateRecordsFromOrders() {
        try {
            // 查询所有已完成的订单 (order_status = 4)
            LambdaQueryWrapper<XianyuOrder> orderQuery = new LambdaQueryWrapper<>();
            orderQuery.eq(XianyuOrder::getOrderStatus, 4);
            List<XianyuOrder> completedOrders = orderMapper.selectList(orderQuery);
            
            if (completedOrders == null || completedOrders.isEmpty()) {
                return;
            }
            
            // 获取已有评价记录的订单ID列表
            List<XianyuRateRecord> allRecords = rateRecordMapper.findPendingRecords(Integer.MAX_VALUE);
            // 这里简化处理，查询所有记录来过滤
            List<String> existingOrderIds = new ArrayList<>();
            for (XianyuRateRecord r : allRecords) {
                existingOrderIds.add(r.getOrderId());
            }
            
            int createdCount = 0;
            for (XianyuOrder order : completedOrders) {
                if (order.getOrderId() == null || existingOrderIds.contains(order.getOrderId())) {
                    continue;
                }
                
                XianyuRateRecord record = new XianyuRateRecord();
                record.setAccountId(order.getXianyuAccountId());
                record.setOrderId(order.getOrderId());
                record.setBuyerUserId(order.getBuyerUserId());
                record.setSId(order.getSId());
                record.setContent("好评"); // 默认评价内容
                record.setStatus(0);
                
                rateRecordMapper.insert(record);
                createdCount++;
            }
            
            if (createdCount > 0) {
                log.info("从已完成订单自动创建了 {} 条待评价记录", createdCount);
            }
            
        } catch (Exception e) {
            log.error("自动创建评价记录失败", e);
        }
    }
}