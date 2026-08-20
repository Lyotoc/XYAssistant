package com.feijimiao.xianyuassistant.event.chatMessageEvent.lister;

import com.feijimiao.xianyuassistant.entity.XianyuChatMessage;
import com.feijimiao.xianyuassistant.entity.XianyuOrder;
import com.feijimiao.xianyuassistant.event.chatMessageEvent.ChatMessageData;
import com.feijimiao.xianyuassistant.event.chatMessageEvent.ChatMessageReceivedEvent;
import com.feijimiao.xianyuassistant.mapper.XianyuChatMessageMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuOrderMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 会保存所有聊天消息
 * 
 * <p>监听 {@link ChatMessageReceivedEvent} 事件，负责将消息异步保存到数据库</p>
 * 
 * <p>特点：</p>
 * <ul>
 *   <li>使用@Async异步执行，不阻塞WebSocket消息接收</li>
 *   <li>自动去重，避免重复保存</li>
 *   <li>独立模块，与其他监听器互不影响</li>
 * </ul>
 * 
 * @author feijimiao
 * @since 1.0
 */
@Slf4j
@Component
public class ChatMessageEventSaveListener {
    
    @Autowired
    private XianyuChatMessageMapper chatMessageMapper;

    @Autowired
    private XianyuOrderMapper orderMapper;
    
    /**
     * 处理聊天消息接收事件 - 保存消息到数据库
     * 
     * @param event 聊天消息接收事件
     */
    @Async
    @EventListener
    public void handleChatMessageReceived(ChatMessageReceivedEvent event) {
        ChatMessageData messageData = event.getMessageData();
        
        // 转换为数据库实体
        XianyuChatMessage message = new XianyuChatMessage();
        BeanUtils.copyProperties(messageData, message);
        message.setMessageSource(XianyuChatMessage.SOURCE_WEBSOCKET);
        
        log.info("【账号{}】[SaveListener]收到ChatMessageReceivedEvent事件: pnmId={}, contentType={}, msgContent={}, orderId={}", 
                message.getXianyuAccountId(), message.getPnmId(), message.getContentType(), message.getMsgContent(), messageData.getOrderId());

        saveOrderSnapshot(messageData);
        
        try {
            // 检查消息是否已存在（去重）
            XianyuChatMessage existing = chatMessageMapper.findByPnmId(
                    message.getXianyuAccountId(), message.getPnmId());
            
            if (existing != null) {
                log.info("【账号{}】[SaveListener]消息已存在，跳过保存: pnmId={}", 
                        message.getXianyuAccountId(), message.getPnmId());
                return;
            }
            
            // 保存消息到数据库
            int result = chatMessageMapper.insert(message);
            
            if (result > 0) {
                log.info("【账号{}】[SaveListener]消息保存成功: pnmId={}, id={}", 
                        message.getXianyuAccountId(), message.getPnmId(), message.getId());
            } else {
                log.error("【账号{}】[SaveListener]保存消息失败: pnmId={}", 
                        message.getXianyuAccountId(), message.getPnmId());
            }
            
        } catch (Exception e) {
            // 检查是否是唯一约束冲突（消息已存在）
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE constraint failed")) {
                log.info("【账号{}】[SaveListener]消息ID冲突，跳过保存: pnmId={}", 
                        message.getXianyuAccountId(), message.getPnmId());
            } else {
                log.error("【账号{}】[SaveListener]异步保存消息异常: pnmId={}, error={}", 
                        message.getXianyuAccountId(), message.getPnmId(), e.getMessage(), e);
            }
        }
    }

    private void saveOrderSnapshot(ChatMessageData messageData) {
        if (messageData.getOrderId() == null || messageData.getOrderId().isBlank()) {
            return;
        }
        XianyuOrder order = new XianyuOrder();
        order.setXianyuAccountId(messageData.getXianyuAccountId());
        order.setOrderId(messageData.getOrderId());
        order.setXyGoodsId(messageData.getXyGoodsId());
        order.setBuyerUserId(normalizeUserId(messageData.getSenderUserId()));
        order.setBuyerUserName(messageData.getSenderUserName());
        order.setOrderStatus(messageData.getOrderStatus());
        order.setOrderStatusText(messageData.getOrderStatusText());
        order.setPnmId(messageData.getPnmId());
        order.setSId(messageData.getSId());
        order.setReminderUrl(messageData.getReminderUrl());
        order.setOrderCreateTime(messageData.getMessageTime());
        if (Integer.valueOf(2).equals(messageData.getOrderStatus())) {
            order.setOrderPayTime(messageData.getMessageTime());
        }
        order.setCompleteMsg(messageData.getOrderSnapshot() != null
                ? messageData.getOrderSnapshot() : messageData.getCompleteMsg());
        try {
            orderMapper.upsertFromMessage(order);
        } catch (Exception e) {
            // 订单快照失败不能阻断聊天消息持久化；后续重复事件仍可补写。
            log.error("【账号{}】保存订单消息快照失败: pnmId={}, orderId={}",
                    messageData.getXianyuAccountId(), messageData.getPnmId(), messageData.getOrderId(), e);
        }
    }

    private String normalizeUserId(String userId) {
        return userId == null ? null : userId.replace("@goofish", "");
    }
}
