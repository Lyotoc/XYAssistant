package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.*;

/**
 * 聊天会话服务接口
 */
public interface ChatConversationService {
    
    /**
     * 获取会话列表
     * 
     * @param reqDTO 请求参数
     * @return 会话列表
     */
    ResultObject<ChatConversationRespDTO> getConversations(ChatConversationReqDTO reqDTO);
    
    /**
     * 获取会话的消息列表
     * 
     * @param reqDTO 请求参数
     * @return 消息列表
     */
    ResultObject<ChatMessageRespDTO> getMessages(ChatMessageReqDTO reqDTO);
    
    /**
     * 获取买家订单列表
     * 
     * @param reqDTO 请求参数
     * @return 订单列表
     */
    ResultObject<BuyerOrdersRespDTO> getBuyerOrders(BuyerOrdersReqDTO reqDTO);
    
    /**
     * 轮询新消息
     * 
     * @param reqDTO 请求参数
     * @return 新消息列表
     */
    ResultObject<PollMessagesRespDTO> pollMessages(PollMessagesReqDTO reqDTO);

    /**
     * 远端清除会话未读；远端成功后才更新本地缓存。
     */
    ResultObject<Boolean> markRead(MarkConversationReadReqDTO reqDTO);
}
