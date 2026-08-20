package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.*;
import com.feijimiao.xianyuassistant.entity.XianyuAccount;
import com.feijimiao.xianyuassistant.mapper.XianyuAccountMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuChatConversationMapper;
import com.feijimiao.xianyuassistant.service.ChatSendService;
import com.feijimiao.xianyuassistant.service.WebSocketService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 聊天消息发送服务实现
 */
@Slf4j
@Service
public class ChatSendServiceImpl implements ChatSendService {
    
    @Autowired
    private WebSocketService webSocketService;
    
    @Autowired
    private XianyuChatConversationMapper conversationMapper;
    
    @Autowired
    private XianyuAccountMapper accountMapper;
    
    @Override
    public ResultObject<Boolean> sendTextMessage(SendTextMessageReqDTO reqDTO) {
        try {
            // 参数验证
            if (reqDTO.getAccountId() == null) {
                return ResultObject.validateFailed("accountId不能为空");
            }
            if (reqDTO.getCid() == null || reqDTO.getCid().isEmpty()) {
                return ResultObject.validateFailed("cid不能为空");
            }
            if (reqDTO.getToId() == null || reqDTO.getToId().isEmpty()) {
                return ResultObject.validateFailed("toId不能为空");
            }
            if (reqDTO.getText() == null || reqDTO.getText().isEmpty()) {
                return ResultObject.validateFailed("text不能为空");
            }
            XianyuAccount account = accountMapper.selectById(reqDTO.getAccountId());
            ResultObject<Boolean> ownershipFailure = validateConversationOwnership(
                    reqDTO.getAccountId(), reqDTO.getCid(), reqDTO.getToId(), account);
            if (ownershipFailure != null) {
                return ownershipFailure;
            }
            
            // 发送消息
            boolean success = webSocketService.sendMessageWithResult(
                    reqDTO.getAccountId(),
                    reqDTO.getCid(),
                    reqDTO.getToId(),
                    reqDTO.getText()
            );
            
            if (success) {
                // 不构造假的 messageId；前端随后从远端历史刷新并按真实 ID 入库。
                return ResultObject.success(true);
            } else {
                return ResultObject.failed("消息发送失败");
            }
            
        } catch (Exception e) {
            log.error("发送文本消息失败: accountId={}, cid={}, toId={}",
                    reqDTO.getAccountId(), reqDTO.getCid(), reqDTO.getToId(), e);
            return ResultObject.failed("发送文本消息失败: " + e.getMessage());
        }
    }
    
    @Override
    public ResultObject<Boolean> sendImageMessage(SendImageMessageReqDTO reqDTO) {
        try {
            // 参数验证
            if (reqDTO.getAccountId() == null) {
                return ResultObject.validateFailed("accountId不能为空");
            }
            if (reqDTO.getCid() == null || reqDTO.getCid().isEmpty()) {
                return ResultObject.validateFailed("cid不能为空");
            }
            if (reqDTO.getToId() == null || reqDTO.getToId().isEmpty()) {
                return ResultObject.validateFailed("toId不能为空");
            }
            if (reqDTO.getImageUrl() == null || reqDTO.getImageUrl().isEmpty()) {
                return ResultObject.validateFailed("imageUrl不能为空");
            }
            XianyuAccount account = accountMapper.selectById(reqDTO.getAccountId());
            ResultObject<Boolean> ownershipFailure = validateConversationOwnership(
                    reqDTO.getAccountId(), reqDTO.getCid(), reqDTO.getToId(), account);
            if (ownershipFailure != null) {
                return ownershipFailure;
            }
            
            int width = reqDTO.getWidth() != null ? reqDTO.getWidth() : 0;
            int height = reqDTO.getHeight() != null ? reqDTO.getHeight() : 0;
            
            // 发送图片消息
            boolean success = webSocketService.sendImageMessageWithResult(
                    reqDTO.getAccountId(),
                    reqDTO.getCid(),
                    reqDTO.getToId(),
                    reqDTO.getImageUrl(),
                    width,
                    height
            );
            
            if (success) {
                // 由远端历史刷新取得真实 messageId 后再缓存。
                return ResultObject.success(true);
            } else {
                return ResultObject.failed("图片消息发送失败");
            }
            
        } catch (Exception e) {
            log.error("发送图片消息失败: accountId={}, cid={}, toId={}",
                    reqDTO.getAccountId(), reqDTO.getCid(), reqDTO.getToId(), e);
            return ResultObject.failed("发送图片消息失败: " + e.getMessage());
        }
    }
    
    @Override
    public ResultObject<Boolean> recallMessage(RecallMessageReqDTO reqDTO) {
        try {
            // 参数验证
            if (reqDTO.getAccountId() == null) {
                return ResultObject.validateFailed("accountId不能为空");
            }
            if (reqDTO.getMessageId() == null || reqDTO.getMessageId().isEmpty()) {
                return ResultObject.validateFailed("messageId不能为空");
            }
            
            // TODO: 调用闲鱼消息撤回 API
            // 这里需要根据闲鱼的撤回消息接口实现
            // 暂时返回成功
            log.warn("消息撤回功能暂未实现: accountId={}, messageId={}",
                    reqDTO.getAccountId(), reqDTO.getMessageId());
            
            return ResultObject.failed("消息撤回功能暂未实现");
            
        } catch (Exception e) {
            log.error("撤回消息失败: accountId={}, messageId={}",
                    reqDTO.getAccountId(), reqDTO.getMessageId(), e);
            return ResultObject.failed("撤回消息失败: " + e.getMessage());
        }
    }
    
    @Override
    public ResultObject<Boolean> blockUser(BlockUserReqDTO reqDTO) {
        try {
            // 参数验证
            if (reqDTO.getAccountId() == null) {
                return ResultObject.validateFailed("accountId不能为空");
            }
            if (reqDTO.getUserId() == null || reqDTO.getUserId().isEmpty()) {
                return ResultObject.validateFailed("userId不能为空");
            }
            
            // TODO: 调用闲鱼官方黑名单 API
            // 这里需要根据闲鱼的拉黑用户接口实现
            // 暂时返回成功
            log.warn("拉黑用户功能暂未实现: accountId={}, userId={}",
                    reqDTO.getAccountId(), reqDTO.getUserId());
            
            return ResultObject.failed("拉黑用户功能暂未实现");
            
        } catch (Exception e) {
            log.error("拉黑用户失败: accountId={}, userId={}",
                    reqDTO.getAccountId(), reqDTO.getUserId(), e);
            return ResultObject.failed("拉黑用户失败: " + e.getMessage());
        }
    }
    
    private ResultObject<Boolean> validateConversationOwnership(Long accountId, String cid,
                                                                String toId, XianyuAccount account) {
        if (account == null) {
            return ResultObject.validateFailed("账号不存在");
        }
        var conversation = conversationMapper.findByAccountIdAndCid(accountId, cid);
        if (conversation == null) {
            return ResultObject.forbidden(null);
        }
        if (!Integer.valueOf(1).equals(conversation.getSessionType())) {
            return ResultObject.failed(422, "该系统会话不支持普通聊天消息发送");
        }
        String expectedPeer = cleanId(conversation.getPeerUserId());
        if (expectedPeer == null || !expectedPeer.equals(cleanId(toId))) {
            return ResultObject.forbidden(null);
        }
        return null;
    }

    private String cleanId(String value) {
        return value == null ? null : value.replace("@goofish", "");
    }
}
