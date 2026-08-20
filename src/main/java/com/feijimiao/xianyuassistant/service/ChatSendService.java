package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.*;

/**
 * 聊天消息发送服务接口
 */
public interface ChatSendService {
    
    /**
     * 发送文本消息
     *
     * @param reqDTO 请求参数
     * @return 是否成功
     */
    ResultObject<Boolean> sendTextMessage(SendTextMessageReqDTO reqDTO);
    
    /**
     * 发送图片消息
     *
     * @param reqDTO 请求参数
     * @return 是否成功
     */
    ResultObject<Boolean> sendImageMessage(SendImageMessageReqDTO reqDTO);
    
    /**
     * 撤回消息
     *
     * @param reqDTO 请求参数
     * @return 是否成功
     */
    ResultObject<Boolean> recallMessage(RecallMessageReqDTO reqDTO);
    
    /**
     * 拉黑用户
     *
     * @param reqDTO 请求参数
     * @return 是否成功
     */
    ResultObject<Boolean> blockUser(BlockUserReqDTO reqDTO);
}