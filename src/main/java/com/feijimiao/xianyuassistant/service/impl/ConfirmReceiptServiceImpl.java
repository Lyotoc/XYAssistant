package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.entity.XianyuOrder;
import com.feijimiao.xianyuassistant.entity.XianyuSysSetting;
import com.feijimiao.xianyuassistant.mapper.XianyuOrderMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuSysSettingMapper;
import com.feijimiao.xianyuassistant.service.ConfirmReceiptService;
import com.feijimiao.xianyuassistant.service.WebSocketService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 确认收货服务实现
 */
@Slf4j
@Service
public class ConfirmReceiptServiceImpl implements ConfirmReceiptService {
    
    @Autowired
    private WebSocketService webSocketService;
    
    @Autowired
    private XianyuSysSettingMapper sysSettingMapper;
    
    @Autowired
    private XianyuOrderMapper orderMapper;
    
    private final Random random = new Random();
    
    // 记录已发送确认收货提醒的订单ID，防止重复发送
    private final Set<String> sentOrderIds = ConcurrentHashMap.newKeySet();
    
    // 默认确认收货提醒消息模板
    private static final List<String> DEFAULT_CONFIRM_RECEIPT_TEMPLATES = Arrays.asList(
            "亲，商品已经发货了，如果收到满意的话，记得确认收货哦，谢谢！",
            "亲，商品应该已经到了，麻烦确认收货一下，感谢支持！",
            "亲，交易快完成了，如果收到商品没问题，麻烦确认收货，谢谢！",
            "亲，商品已送达，确认收货后我们就能完成交易啦，感谢！"
    );
    
    @Override
    public boolean sendConfirmReceiptReminder(Long accountId, String buyerUserId, String sId) {
        try {
            if (accountId == null || buyerUserId == null || sId == null) {
                log.error("发送确认收货提醒参数不完整: accountId={}, buyerUserId={}, sId={}",
                        accountId, buyerUserId, sId);
                return false;
            }
            
            // 获取消息模板
            String message = getRandomConfirmReceiptMessage();
            
            // 发送消息
            boolean success = webSocketService.sendMessage(accountId, sId, buyerUserId, message);
            
            if (success) {
                log.info("确认收货提醒发送成功: accountId={}, buyerUserId={}", accountId, buyerUserId);
            } else {
                log.error("确认收货提醒发送失败: accountId={}, buyerUserId={}", accountId, buyerUserId);
            }
            
            return success;
            
        } catch (Exception e) {
            log.error("发送确认收货提醒失败: accountId={}, buyerUserId={}", accountId, buyerUserId, e);
            return false;
        }
    }
    
    @Override
    @Scheduled(fixedRate = 3600000) // 每小时执行一次
    public void executeConfirmReceiptTask() {
        try {
            // 检查确认收货功能是否启用
            if (!isConfirmReceiptEnabled()) {
                return;
            }
            
            log.info("开始执行确认收货提醒任务");
            
            // 获取延迟时间（小时）
            int delayHours = getConfirmReceiptDelayHours();
            
            // 查询已发货但未确认收货的订单
            LambdaQueryWrapper<XianyuOrder> queryWrapper = new LambdaQueryWrapper<>();
            queryWrapper.eq(XianyuOrder::getOrderStatus, 3) // 已发货
                       .isNotNull(XianyuOrder::getOrderDeliveryTime)
                       .le(XianyuOrder::getOrderDeliveryTime, 
                           System.currentTimeMillis() - (delayHours * 3600 * 1000L));
            
            List<XianyuOrder> orders = orderMapper.selectList(queryWrapper);
            
            if (orders == null || orders.isEmpty()) {
                log.info("没有需要发送确认收货提醒的订单");
                return;
            }
            
            log.info("找到 {} 个需要发送确认收货提醒的订单", orders.size());
            
            for (XianyuOrder order : orders) {
                try {
                    // 去重：如果已发送过，跳过
                    if (sentOrderIds.contains(order.getOrderId())) {
                        log.debug("跳过已发送的确认收货提醒: orderId={}", order.getOrderId());
                        continue;
                    }
                    
                    // 发送确认收货提醒
                    boolean success = sendConfirmReceiptReminder(
                            order.getXianyuAccountId(),
                            order.getBuyerUserId(),
                            order.getSId()
                    );
                    
                    if (success) {
                        log.info("确认收货提醒发送成功: orderId={}", order.getOrderId());
                        sentOrderIds.add(order.getOrderId());
                    }
                    
                    // 间隔2秒，避免频率过高
                    Thread.sleep(2000);
                    
                } catch (Exception e) {
                    log.error("发送确认收货提醒失败: orderId={}", order.getOrderId(), e);
                }
            }
            
            log.info("确认收货提醒任务完成");
            
        } catch (Exception e) {
            log.error("执行确认收货提醒任务失败", e);
        }
    }
    
    /**
     * 获取随机的确认收货提醒消息
     */
    private String getRandomConfirmReceiptMessage() {
        // 尝试从数据库获取自定义模板
        LambdaQueryWrapper<XianyuSysSetting> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(XianyuSysSetting::getSettingKey, "confirm_receipt_templates");
        XianyuSysSetting setting = sysSettingMapper.selectOne(queryWrapper);
        
        if (setting != null && setting.getSettingValue() != null && !setting.getSettingValue().isEmpty()) {
            String[] templates = setting.getSettingValue().split("\\|");
            return templates[random.nextInt(templates.length)];
        }
        
        // 使用默认模板
        return DEFAULT_CONFIRM_RECEIPT_TEMPLATES.get(random.nextInt(DEFAULT_CONFIRM_RECEIPT_TEMPLATES.size()));
    }
    
    /**
     * 检查确认收货功能是否启用
     */
    private boolean isConfirmReceiptEnabled() {
        LambdaQueryWrapper<XianyuSysSetting> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(XianyuSysSetting::getSettingKey, "confirm_receipt_enabled");
        XianyuSysSetting setting = sysSettingMapper.selectOne(queryWrapper);
        
        if (setting != null && setting.getSettingValue() != null) {
            return "1".equals(setting.getSettingValue()) || "true".equalsIgnoreCase(setting.getSettingValue());
        }
        
        // 默认启用
        return true;
    }
    
    /**
     * 获取确认收货提醒延迟时间（小时）
     */
    private int getConfirmReceiptDelayHours() {
        LambdaQueryWrapper<XianyuSysSetting> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(XianyuSysSetting::getSettingKey, "confirm_receipt_delay_hours");
        XianyuSysSetting setting = sysSettingMapper.selectOne(queryWrapper);
        
        if (setting != null && setting.getSettingValue() != null) {
            try {
                return Integer.parseInt(setting.getSettingValue());
            } catch (NumberFormatException e) {
                log.warn("确认收货延迟时间配置格式错误: {}", setting.getSettingValue());
            }
        }
        
        // 默认24小时
        return 24;
    }
}