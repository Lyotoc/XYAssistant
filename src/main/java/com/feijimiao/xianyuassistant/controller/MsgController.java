package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.*;
import com.feijimiao.xianyuassistant.service.ChatConversationService;
import com.feijimiao.xianyuassistant.service.ChatMessageService;
import com.feijimiao.xianyuassistant.service.ChatSendService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * 消息管理控制器（合并了原ChatConversationController和ChatSendController）
 */
@Slf4j
@RestController
@RequestMapping("/api/message")
@CrossOrigin(origins = "*")
public class MsgController {

    @Autowired
    private ChatMessageService chatMessageService;
    
    @Autowired
    private ChatConversationService chatConversationService;
    
    @Autowired
    private ChatSendService chatSendService;

    // ============ 基础消息接口（原MsgController） ============

    /**
     * 分页查询消息列表
     * 按时间排序，时间新的在前面
     *
     * @param reqDTO 请求参数
     * @return 消息列表
     */
    @PostMapping("/list")
    public ResultObject<MsgListRespDTO> getMessageList(@RequestBody MsgListReqDTO reqDTO) {
        try {
            log.info("查询消息列表请求: xianyuAccountId={}, conversationId={}, xyGoodsId={}, filterCurrentAccount={}, pageNum={}, pageSize={}",
                    reqDTO.getXianyuAccountId(), reqDTO.getConversationId(), reqDTO.getXyGoodsId(),
                    reqDTO.getFilterCurrentAccount(), reqDTO.getPageNum(), reqDTO.getPageSize());
            return chatMessageService.getMessageList(reqDTO);
        } catch (Exception e) {
            log.error("查询消息列表失败", e);
            return ResultObject.failed("查询消息列表失败: " + e.getMessage());
        }
    }
    
    /**
     * 根据会话ID获取上下文消息（最近50条）
     *
     * @param reqDTO 请求参数（sid, limit）
     * @return 消息列表
     */
    @PostMapping("/context")
    public ResultObject<?> getContextMessages(@RequestBody MsgContextReqDTO reqDTO) {
        try {
            log.info("查询上下文消息请求: sid={}, limit={}", reqDTO.getSid(), reqDTO.getLimit());
            return chatMessageService.getContextMessages(reqDTO);
        } catch (Exception e) {
            log.error("查询上下文消息失败", e);
            return ResultObject.failed("查询上下文消息失败: " + e.getMessage());
        }
    }

    // ============ 会话接口（原ChatConversationController） ============

    /**
     * 获取会话列表
     *
     * @param reqDTO 请求参数
     * @return 会话列表
     */
    @PostMapping("/conversations")
    public ResultObject<ChatConversationRespDTO> getConversations(@RequestBody ChatConversationReqDTO reqDTO) {
        try {
            log.info("获取会话列表请求: accountId={}, pageNum={}, pageSize={}",
                    reqDTO.getAccountId(), reqDTO.getPageNum(), reqDTO.getPageSize());
            return chatConversationService.getConversations(reqDTO);
        } catch (Exception e) {
            log.error("获取会话列表失败", e);
            return ResultObject.failed("获取会话列表失败: " + e.getMessage());
        }
    }
    
    /**
     * 获取会话的消息列表
     *
     * @param reqDTO 请求参数
     * @return 消息列表
     */
    @PostMapping("/chat-messages")
    public ResultObject<ChatMessageRespDTO> getChatMessages(@RequestBody ChatMessageReqDTO reqDTO) {
        try {
            log.info("获取消息列表请求: pnmId={}, accountId={}, pageNum={}, pageSize={}",
                    reqDTO.getPnmId(), reqDTO.getAccountId(), reqDTO.getPageNum(), reqDTO.getPageSize());
            return chatConversationService.getMessages(reqDTO);
        } catch (Exception e) {
            log.error("获取消息列表失败", e);
            return ResultObject.failed("获取消息列表失败: " + e.getMessage());
        }
    }
    
    /**
     * 获取买家订单列表
     *
     * @param reqDTO 请求参数
     * @return 订单列表
     */
    @PostMapping("/buyerOrders")
    public ResultObject<BuyerOrdersRespDTO> getBuyerOrders(@RequestBody BuyerOrdersReqDTO reqDTO) {
        try {
            log.info("获取买家订单列表请求: accountId={}, buyerUserId={}, pageNum={}, pageSize={}",
                    reqDTO.getAccountId(), reqDTO.getBuyerUserId(), reqDTO.getPageNum(), reqDTO.getPageSize());
            return chatConversationService.getBuyerOrders(reqDTO);
        } catch (Exception e) {
            log.error("获取买家订单列表失败", e);
            return ResultObject.failed("获取买家订单列表失败: " + e.getMessage());
        }
    }
    
    /**
     * 轮询新消息
     *
     * @param reqDTO 请求参数
     * @return 新消息列表
     */
    @PostMapping("/poll")
    public ResultObject<PollMessagesRespDTO> pollMessages(@RequestBody PollMessagesReqDTO reqDTO) {
        try {
            log.info("轮询新消息请求: accountId={}, lastMessageTime={}",
                    reqDTO.getAccountId(), reqDTO.getLastMessageTime());
            return chatConversationService.pollMessages(reqDTO);
        } catch (Exception e) {
            log.error("轮询新消息失败", e);
            return ResultObject.failed("轮询新消息失败: " + e.getMessage());
        }
    }

    @PostMapping("/mark-read")
    public ResultObject<Boolean> markRead(@RequestBody MarkConversationReadReqDTO reqDTO) {
        return chatConversationService.markRead(reqDTO);
    }

    // ============ 发送接口（原ChatSendController） ============

    /**
     * 发送文本消息
     *
     * @param reqDTO 请求参数
     * @return 是否成功
     */
    @PostMapping("/sendText")
    public ResultObject<Boolean> sendTextMessage(@RequestBody SendTextMessageReqDTO reqDTO) {
        try {
            log.info("发送文本消息请求: accountId={}, cid={}, toId={}",
                    reqDTO.getAccountId(), reqDTO.getCid(), reqDTO.getToId());
            return chatSendService.sendTextMessage(reqDTO);
        } catch (Exception e) {
            log.error("发送文本消息失败", e);
            return ResultObject.failed("发送文本消息失败: " + e.getMessage());
        }
    }
    
    /**
     * 发送图片消息
     *
     * @param reqDTO 请求参数
     * @return 是否成功
     */
    @PostMapping("/sendImage")
    public ResultObject<Boolean> sendImageMessage(@RequestBody SendImageMessageReqDTO reqDTO) {
        try {
            log.info("发送图片消息请求: accountId={}, cid={}, toId={}",
                    reqDTO.getAccountId(), reqDTO.getCid(), reqDTO.getToId());
            return chatSendService.sendImageMessage(reqDTO);
        } catch (Exception e) {
            log.error("发送图片消息失败", e);
            return ResultObject.failed("发送图片消息失败: " + e.getMessage());
        }
    }
    
    /**
     * 撤回消息
     *
     * @param reqDTO 请求参数
     * @return 是否成功
     */
    @PostMapping("/recall")
    public ResultObject<Boolean> recallMessage(@RequestBody RecallMessageReqDTO reqDTO) {
        try {
            log.info("撤回消息请求: accountId={}, messageId={}",
                    reqDTO.getAccountId(), reqDTO.getMessageId());
            return chatSendService.recallMessage(reqDTO);
        } catch (Exception e) {
            log.error("撤回消息失败", e);
            return ResultObject.failed("撤回消息失败: " + e.getMessage());
        }
    }
    
    /**
     * 拉黑用户
     *
     * @param reqDTO 请求参数
     * @return 是否成功
     */
    @PostMapping("/blockUser")
    public ResultObject<Boolean> blockUser(@RequestBody BlockUserReqDTO reqDTO) {
        try {
            log.info("拉黑用户请求: accountId={}, userId={}",
                    reqDTO.getAccountId(), reqDTO.getUserId());
            return chatSendService.blockUser(reqDTO);
        } catch (Exception e) {
            log.error("拉黑用户失败", e);
            return ResultObject.failed("拉黑用户失败: " + e.getMessage());
        }
    }
}
