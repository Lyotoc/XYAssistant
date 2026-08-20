package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.entity.XianyuRateRecord;
import com.feijimiao.xianyuassistant.entity.XianyuSysSetting;
import com.feijimiao.xianyuassistant.mapper.XianyuRateRecordMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuSysSettingMapper;
import com.feijimiao.xianyuassistant.service.RedFlowerService;
import com.feijimiao.xianyuassistant.service.WebSocketService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * 小红花服务实现
 */
@Slf4j
@Service
public class RedFlowerServiceImpl implements RedFlowerService {
    
    @Autowired
    private WebSocketService webSocketService;
    
    @Autowired
    private XianyuSysSettingMapper sysSettingMapper;
    
    @Autowired
    private XianyuRateRecordMapper rateRecordMapper;
    
    private final Random random = new Random();
    
    // 默认小红花请求消息模板
    private static final List<String> DEFAULT_RED_FLOWER_TEMPLATES = Arrays.asList(
            "亲，如果满意的话，麻烦给个好评哦，谢谢支持！",
            "亲，商品还满意吗？如果可以的话，麻烦给个好评，感谢！",
            "感谢亲的购买，如果觉得不错，麻烦给个好评鼓励一下哦！",
            "亲，交易完成了，如果满意的话，给个小红花吧，谢谢！"
    );
    
    @Override
    public boolean sendRedFlowerRequest(Long accountId, String buyerUserId, String sId) {
        try {
            if (accountId == null || buyerUserId == null || sId == null) {
                log.error("发送小红花请求参数不完整: accountId={}, buyerUserId={}, sId={}",
                        accountId, buyerUserId, sId);
                return false;
            }
            
            // 获取消息模板
            String message = getRandomRedFlowerMessage();
            
            // 发送消息
            boolean success = webSocketService.sendMessage(accountId, sId, buyerUserId, message);
            
            if (success) {
                log.info("小红花请求发送成功: accountId={}, buyerUserId={}", accountId, buyerUserId);
            } else {
                log.error("小红花请求发送失败: accountId={}, buyerUserId={}", accountId, buyerUserId);
            }
            
            return success;
            
        } catch (Exception e) {
            log.error("发送小红花请求失败: accountId={}, buyerUserId={}", accountId, buyerUserId, e);
            return false;
        }
    }
    
    @Override
    @Scheduled(fixedRate = 1800000) // 每30分钟执行一次
    public void executeRedFlowerTask() {
        try {
            // 检查小红花功能是否启用
            if (!isRedFlowerEnabled()) {
                return;
            }
            
            log.info("开始执行小红花任务");
            
            // 查询已评价(status=1)的记录
            List<XianyuRateRecord> records = rateRecordMapper.findRatedRecords(100);
            
            if (records == null || records.isEmpty()) {
                log.info("没有需要发送小红花的记录");
                return;
            }
            
            log.info("找到 {} 条需要发送小红花的记录", records.size());
            
            for (XianyuRateRecord record : records) {
                try {
                    if (record.getSId() == null || record.getSId().isEmpty()) {
                        log.warn("跳过小红花发送: sId为空, orderId={}", record.getOrderId());
                        continue;
                    }
                    // 发送小红花请求
                    boolean success = sendRedFlowerRequest(
                            record.getAccountId(),
                            record.getBuyerUserId(),
                            record.getSId()
                    );
                    
                    if (success) {
                        log.info("小红花请求发送成功: orderId={}", record.getOrderId());
                    }
                    
                    // 间隔2秒，避免频率过高
                    Thread.sleep(2000);
                    
                } catch (Exception e) {
                    log.error("发送小红花请求失败: orderId={}", record.getOrderId(), e);
                }
            }
            
            log.info("小红花任务完成");
            
        } catch (Exception e) {
            log.error("执行小红花任务失败", e);
        }
    }
    
    /**
     * 获取随机的小红花请求消息
     */
    private String getRandomRedFlowerMessage() {
        // 尝试从数据库获取自定义模板
        LambdaQueryWrapper<XianyuSysSetting> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(XianyuSysSetting::getSettingKey, "red_flower_templates");
        XianyuSysSetting setting = sysSettingMapper.selectOne(queryWrapper);
        
        if (setting != null && setting.getSettingValue() != null && !setting.getSettingValue().isEmpty()) {
            String[] templates = setting.getSettingValue().split("\\|");
            return templates[random.nextInt(templates.length)];
        }
        
        // 使用默认模板
        return DEFAULT_RED_FLOWER_TEMPLATES.get(random.nextInt(DEFAULT_RED_FLOWER_TEMPLATES.size()));
    }
    
    /**
     * 检查小红花功能是否启用
     */
    private boolean isRedFlowerEnabled() {
        LambdaQueryWrapper<XianyuSysSetting> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(XianyuSysSetting::getSettingKey, "red_flower_enabled");
        XianyuSysSetting setting = sysSettingMapper.selectOne(queryWrapper);
        
        if (setting != null && setting.getSettingValue() != null) {
            return "1".equals(setting.getSettingValue()) || "true".equalsIgnoreCase(setting.getSettingValue());
        }
        
        // 默认启用
        return true;
    }
}