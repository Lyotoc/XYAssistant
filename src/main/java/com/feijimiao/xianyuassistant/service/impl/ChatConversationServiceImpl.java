package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.*;
import com.feijimiao.xianyuassistant.entity.XianyuAccount;
import com.feijimiao.xianyuassistant.entity.XianyuChatMessage;
import com.feijimiao.xianyuassistant.entity.XianyuChatConversation;
import com.feijimiao.xianyuassistant.entity.XianyuOrder;
import com.feijimiao.xianyuassistant.mapper.XianyuAccountMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuChatMessageMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuChatConversationMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuOrderMapper;
import com.feijimiao.xianyuassistant.service.ChatConversationService;
import com.feijimiao.xianyuassistant.service.XianyuSessionRemoteService;
import com.feijimiao.xianyuassistant.service.XianyuUserProfileService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 聊天会话服务实现
 */
@Slf4j
@Service
public class ChatConversationServiceImpl implements ChatConversationService {
    /**
     * 消息管理 HAR 中 user.query 实际出现的会话类型。
     * 未抓到的类型不能推测为 type=10 后调用远端。
     */
    private static final Set<Integer> PROFILE_SESSION_TYPES = Set.of(1, 3, 24);
    
    @Autowired
    private XianyuChatMessageMapper chatMessageMapper;

    @Autowired
    private XianyuChatConversationMapper conversationMapper;

    @Autowired
    private XianyuSessionRemoteService remoteService;

    @Autowired(required = false)
    private XianyuUserProfileService userProfileService;
    
    @Autowired
    private XianyuAccountMapper accountMapper;
    
    @Autowired
    private XianyuOrderMapper orderMapper;
    
    @Override
    public ResultObject<ChatConversationRespDTO> getConversations(ChatConversationReqDTO reqDTO) {
        try {
            if (reqDTO.getAccountId() == null) {
                return ResultObject.validateFailed("accountId不能为空");
            }
            XianyuAccount account = accountMapper.selectById(reqDTO.getAccountId());
            if (account == null) {
                return ResultObject.validateFailed("账号不存在");
            }
            int pageSize = normalizedPageSize(reqDTO.getPageSize(), 30, 50);
            XianyuSessionRemoteService.ConversationPage page = remoteService.fetchConversations(
                    account.getId(), account.getUnb(), reqDTO.getCursor(), pageSize);

            long syncedAt = System.currentTimeMillis();
            String profileWarning = null;
            boolean profileLookupAvailable = true;
            for (ConversationDTO dto : page.getConversations()) {
                dto.setAccountNote(account.getAccountNote());
                XianyuChatConversation cached =
                        conversationMapper.findByAccountIdAndCid(account.getId(), dto.getCid());
                mergeCachedProfile(dto, cached);

                if (profileLookupAvailable && shouldFetchProfile(dto)) {
                    try {
                        XianyuUserProfileService.Profile profile = userProfileService.fetchPeerProfile(
                                account.getId(), dto.getCid(), dto.getSessionType());
                        if (profile != null) {
                            if (profile.getName() != null && !profile.getName().isBlank()) {
                                dto.setBuyerUserName(profile.getName());
                            }
                            if (profile.getAvatar() != null && !profile.getAvatar().isBlank()) {
                                dto.setBuyerAvatar(profile.getAvatar());
                            }
                        }
                    } catch (Exception e) {
                        // 用户资料是辅助信息。一次失败后停止本页后续补全，避免刷新时形成请求风暴；
                        // 已成功取得的 LWP 会话主数据仍应返回并同步。
                        profileLookupAvailable = false;
                        profileWarning = profileWarning(e);
                        log.warn("闲鱼会话资料补全降级: accountId={}, sessionType={}, error={}",
                                account.getId(), dto.getSessionType(), e.getMessage());
                    }
                }
            }

            // LWP 整页已成功解析。资料失败时 DTO 已合并旧缓存，不会用空值覆盖旧资料。
            for (ConversationDTO dto : page.getConversations()) {
                conversationMapper.upsert(toConversationCache(dto, syncedAt, page.getNextCursor()));
            }

            ChatConversationRespDTO respDTO = new ChatConversationRespDTO();
            respDTO.setList(page.getConversations());
            respDTO.setTotalCount(page.getConversations().size());
            respDTO.setPageNum(reqDTO.getPageNum() == null ? 1 : reqDTO.getPageNum());
            respDTO.setPageSize(pageSize);
            respDTO.setTotalPage(page.isHasMore() ? respDTO.getPageNum() + 1 : respDTO.getPageNum());
            respDTO.setNextCursor(page.getNextCursor());
            respDTO.setHasMore(page.isHasMore());
            respDTO.setProfileWarning(profileWarning);
            return ResultObject.success(respDTO);
        } catch (Exception e) {
            log.warn("获取闲鱼会话列表失败: accountId={}, error={}", reqDTO.getAccountId(), e.getMessage());
            return ResultObject.failed(readableRemoteError("获取闲鱼会话列表失败", e));
        }
    }
    
    @Override
    public ResultObject<ChatMessageRespDTO> getMessages(ChatMessageReqDTO reqDTO) {
        try {
            if (reqDTO.getAccountId() == null) {
                return ResultObject.validateFailed("accountId不能为空");
            }
            String cid = firstNonBlank(reqDTO.getCid(), reqDTO.getPnmId());
            if (cid == null) {
                return ResultObject.validateFailed("cid不能为空");
            }
            XianyuAccount account = accountMapper.selectById(reqDTO.getAccountId());
            if (account == null) {
                return ResultObject.validateFailed("账号不存在");
            }
            XianyuChatConversation cached = conversationMapper.findByAccountIdAndCid(account.getId(), cid);
            if (cached == null) {
                return ResultObject.forbidden(null);
            }
            int pageSize = normalizedPageSize(reqDTO.getPageSize(), 20, 50);
            if (!Objects.equals(cached.getSessionType(), 1)) {
                return ResultObject.success(unavailableHistoryResponse(
                        reqDTO, cached, account.getAccountNote(), pageSize,
                        "该系统会话使用闲鱼独立消息协议，当前仅支持查看会话摘要"));
            }
            XianyuSessionRemoteService.MessagePage page = remoteService.fetchMessages(
                    account.getId(), account.getUnb(), cid, reqDTO.getCursor(), pageSize);

            if (page.isHistoryAvailable()) {
                // 先完整解析整页，再同步；解析/远端失败不会执行任何 upsert。
                for (XianyuChatMessage message : page.getCacheMessages()) {
                    chatMessageMapper.upsert(message);
                    syncRemotePaymentOrder(message);
                }
            }

            ChatMessageRespDTO respDTO = new ChatMessageRespDTO();
            respDTO.setList(page.getMessages());
            respDTO.setTotalCount(page.getMessages().size());
            respDTO.setPageNum(reqDTO.getPageNum() == null ? 1 : reqDTO.getPageNum());
            respDTO.setPageSize(pageSize);
            respDTO.setTotalPage(page.isHasMore() ? respDTO.getPageNum() + 1 : respDTO.getPageNum());
            respDTO.setNextCursor(page.getNextCursor());
            respDTO.setHasMore(page.isHasMore());
            respDTO.setConversation(toConversationDto(cached, account.getAccountNote()));
            respDTO.setHistoryAvailable(page.isHistoryAvailable());
            respDTO.setHistoryMessage(page.getHistoryMessage());
            return ResultObject.success(respDTO);
        } catch (Exception e) {
            log.warn("获取闲鱼历史消息失败: accountId={}, cid={}, error={}",
                    reqDTO.getAccountId(), firstNonBlank(reqDTO.getCid(), reqDTO.getPnmId()), e.getMessage());
            return ResultObject.failed(readableRemoteError("获取闲鱼历史消息失败", e));
        }
    }

    private void syncRemotePaymentOrder(XianyuChatMessage message) {
        if (!Integer.valueOf(26).equals(message.getContentType())) {
            return;
        }
        String orderId = queryParameter(message.getReminderUrl(), "orderId");
        if (orderId == null) {
            orderId = queryParameter(message.getReminderUrl(), "id");
        }
        if (orderId == null) {
            return;
        }
        XianyuOrder order = new XianyuOrder();
        order.setXianyuAccountId(message.getXianyuAccountId());
        order.setOrderId(orderId);
        order.setXyGoodsId(message.getXyGoodsId());
        order.setBuyerUserId(message.getSenderUserId() == null
                ? null : message.getSenderUserId().replace("@goofish", ""));
        order.setBuyerUserName(message.getSenderUserName());
        order.setOrderStatus(2);
        order.setOrderStatusText("等待卖家发货");
        order.setPnmId(message.getPnmId());
        order.setSId(message.getSId());
        order.setReminderUrl(message.getReminderUrl());
        order.setOrderCreateTime(message.getMessageTime());
        order.setOrderPayTime(message.getMessageTime());
        order.setCompleteMsg(message.getCompleteMsg());
        orderMapper.upsertFromMessage(order);
    }

    private String queryParameter(String url, String name) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String marker = name + "=";
        int start = url.indexOf(marker);
        if (start < 0) {
            return null;
        }
        start += marker.length();
        int end = url.indexOf('&', start);
        String value = end < 0 ? url.substring(start) : url.substring(start, end);
        return value.isBlank() ? null : value;
    }
    
    @Override
    public ResultObject<BuyerOrdersRespDTO> getBuyerOrders(BuyerOrdersReqDTO reqDTO) {
        try {
            if (reqDTO.getAccountId() == null) {
                return ResultObject.validateFailed("accountId不能为空");
            }
            if (reqDTO.getBuyerUserId() == null || reqDTO.getBuyerUserId().isEmpty()) {
                return ResultObject.validateFailed("buyerUserId不能为空");
            }
            if (accountMapper.selectById(reqDTO.getAccountId()) == null) {
                return ResultObject.validateFailed("账号不存在");
            }
            if (conversationMapper.countByAccountIdAndPeerUserId(
                    reqDTO.getAccountId(), reqDTO.getBuyerUserId().replace("@goofish", "")) == 0) {
                return ResultObject.forbidden(null);
            }
            
            int pageNum = reqDTO.getPageNum() != null && reqDTO.getPageNum() > 0 ? reqDTO.getPageNum() : 1;
            int pageSize = normalizedPageSize(reqDTO.getPageSize(), 10, 50);
            long offsetValue = (long) (pageNum - 1) * pageSize;
            if (offsetValue > Integer.MAX_VALUE) {
                return ResultObject.validateFailed("分页参数超出范围");
            }
            int offset = (int) offsetValue;
            String buyerUserId = reqDTO.getBuyerUserId().replace("@goofish", "");
            List<XianyuOrder> orders = orderMapper.selectBuyerOrders(
                    reqDTO.getAccountId(), buyerUserId, pageSize, offset);
            long totalCount = orderMapper.countBuyerOrders(reqDTO.getAccountId(), buyerUserId);
            
            // 转换为DTO
            List<BuyerOrderDTO> orderDTOList = new ArrayList<>();
            if (orders != null) {
                for (XianyuOrder order : orders) {
                    BuyerOrderDTO dto = new BuyerOrderDTO();
                    dto.setOrderId(order.getOrderId());
                    dto.setXyGoodsId(order.getXyGoodsId());
                    dto.setGoodsTitle(order.getGoodsTitle());
                    dto.setOrderAmount(order.getOrderAmount());
                    dto.setOrderAmountText(order.getOrderAmountText());
                    dto.setOrderStatus(order.getOrderStatus());
                    dto.setOrderStatusText(order.getOrderStatusText());
                    
                    // 转换时间
                    if (order.getOrderCreateTime() != null) {
                        dto.setOrderCreateTime(java.time.LocalDateTime.ofInstant(
                            java.time.Instant.ofEpochMilli(order.getOrderCreateTime()),
                            java.time.ZoneId.systemDefault()));
                    }
                    if (order.getOrderPayTime() != null) {
                        dto.setOrderPayTime(java.time.LocalDateTime.ofInstant(
                            java.time.Instant.ofEpochMilli(order.getOrderPayTime()),
                            java.time.ZoneId.systemDefault()));
                    }
                    if (order.getOrderDeliveryTime() != null) {
                        dto.setOrderDeliveryTime(java.time.LocalDateTime.ofInstant(
                            java.time.Instant.ofEpochMilli(order.getOrderDeliveryTime()),
                            java.time.ZoneId.systemDefault()));
                    }
                    if (order.getOrderCompleteTime() != null) {
                        dto.setOrderCompleteTime(java.time.LocalDateTime.ofInstant(
                            java.time.Instant.ofEpochMilli(order.getOrderCompleteTime()),
                            java.time.ZoneId.systemDefault()));
                    }
                    
                    orderDTOList.add(dto);
                }
            }
            
            // 计算总页数
            int totalPage = (int) Math.ceil((double) totalCount / pageSize);
            if (totalPage == 0 && totalCount > 0) {
                totalPage = 1;
            }
            
            // 构建响应
            BuyerOrdersRespDTO respDTO = new BuyerOrdersRespDTO();
            respDTO.setList(orderDTOList);
            respDTO.setTotalCount((int) Math.min(totalCount, Integer.MAX_VALUE));
            respDTO.setPageNum(pageNum);
            respDTO.setPageSize(pageSize);
            respDTO.setTotalPage(totalPage);
            
            return ResultObject.success(respDTO);
            
        } catch (Exception e) {
            log.error("获取买家订单列表失败: accountId={}, buyerUserId={}",
                    reqDTO.getAccountId(), reqDTO.getBuyerUserId(), e);
            return ResultObject.failed("获取买家订单列表失败: " + e.getMessage());
        }
    }
    
    @Override
    public ResultObject<PollMessagesRespDTO> pollMessages(PollMessagesReqDTO reqDTO) {
        try {
            if (reqDTO.getAccountId() == null) {
                return ResultObject.validateFailed("accountId不能为空");
            }
            XianyuAccount account = accountMapper.selectById(reqDTO.getAccountId());
            if (account == null) {
                return ResultObject.validateFailed("账号不存在");
            }
            
            Long lastMessageTime = reqDTO.getLastMessageTime();
            if (lastMessageTime == null) {
                lastMessageTime = 0L;
            }
            
            // 本地表只承担实时事件通知；页面随后重新拉取闲鱼远端权威数据。
            List<XianyuChatMessage> newMessages = chatMessageMapper.findNewWebSocketMessages(
                    reqDTO.getAccountId(), lastMessageTime, reqDTO.getLastEventId());
            
            // 获取当前账号的UNB（用于判断是否是自己发送的消息）
            String currentAccountUnb = account.getUnb();
            
            // 转换为DTO
            List<ChatMessageDTO> messageDTOList = new ArrayList<>();
            Long latestMessageTime = lastMessageTime;
            Long latestEventId = reqDTO.getLastEventId();
            
            if (newMessages != null) {
                for (XianyuChatMessage msg : newMessages) {
                    ChatMessageDTO dto = new ChatMessageDTO();
                    dto.setId(msg.getId());
                    dto.setPnmId(msg.getPnmId());
                    dto.setSId(msg.getSId());
                    dto.setAccountId(msg.getXianyuAccountId());
                    dto.setContentType(msg.getContentType());
                    dto.setMsgContent(msg.getMsgContent());
                    dto.setSenderUserId(msg.getSenderUserId());
                    dto.setSenderUserName(msg.getSenderUserName());
                    dto.setReminderUrl(msg.getReminderUrl());
                    dto.setXyGoodsId(msg.getXyGoodsId());
                    dto.setMessageTime(msg.getMessageTime());
                    dto.setCreateTime(msg.getCreateTime());
                    
                    // 判断是否是自己发送的消息
                    if (currentAccountUnb != null && currentAccountUnb.equals(msg.getSenderUserId())) {
                        dto.setIsSelf(true);
                    } else {
                        dto.setIsSelf(false);
                    }
                    
                    messageDTOList.add(dto);
                    
                    // 更新最新消息时间
                    if (msg.getMessageTime() != null
                            && (msg.getMessageTime() > latestMessageTime
                            || (msg.getMessageTime().equals(latestMessageTime)
                            && msg.getId() != null
                            && (latestEventId == null || msg.getId() > latestEventId)))) {
                        latestMessageTime = msg.getMessageTime();
                        latestEventId = msg.getId();
                    }
                }
            }
            
            // 构建响应
            PollMessagesRespDTO respDTO = new PollMessagesRespDTO();
            respDTO.setMessages(messageDTOList);
            respDTO.setLatestMessageTime(latestMessageTime);
            respDTO.setLatestEventId(latestEventId);
            respDTO.setHasNewMessages(!messageDTOList.isEmpty());
            
            return ResultObject.success(respDTO);
            
        } catch (Exception e) {
            log.error("轮询新消息失败: accountId={}, lastMessageTime={}",
                    reqDTO.getAccountId(), reqDTO.getLastMessageTime(), e);
            return ResultObject.failed("轮询新消息失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<Boolean> markRead(MarkConversationReadReqDTO reqDTO) {
        if (reqDTO.getAccountId() == null) {
            return ResultObject.validateFailed("accountId不能为空");
        }
        if (reqDTO.getCid() == null || reqDTO.getCid().isBlank()) {
            return ResultObject.validateFailed("cid不能为空");
        }
        if (reqDTO.getLastMessageId() == null || reqDTO.getLastMessageId().isBlank()) {
            return ResultObject.validateFailed("lastMessageId不能为空");
        }
        XianyuAccount account = accountMapper.selectById(reqDTO.getAccountId());
        if (account == null) {
            return ResultObject.validateFailed("账号不存在");
        }
        XianyuChatConversation conversation =
                conversationMapper.findByAccountIdAndCid(account.getId(), reqDTO.getCid());
        if (conversation == null
                || !reqDTO.getLastMessageId().equals(conversation.getLastMessageId())) {
            return ResultObject.forbidden(null);
        }
        if (!Objects.equals(conversation.getSessionType(), 1)) {
            return ResultObject.failed(422, "该系统会话不支持普通聊天已读操作");
        }
        try {
            remoteService.markRead(account.getId(), conversation.getCid(), reqDTO.getLastMessageId());
            conversationMapper.markRead(account.getId(), conversation.getCid(), System.currentTimeMillis());
            return ResultObject.success(true);
        } catch (Exception e) {
            log.warn("标记闲鱼会话已读失败: accountId={}, cid={}, error={}",
                    account.getId(), conversation.getCid(), e.getMessage());
            return ResultObject.failed(readableRemoteError("标记闲鱼会话已读失败", e));
        }
    }

    private int normalizedPageSize(Integer requested, int defaultValue, int maximum) {
        if (requested == null || requested <= 0) return defaultValue;
        return Math.min(requested, maximum);
    }

    private ChatMessageRespDTO unavailableHistoryResponse(ChatMessageReqDTO request,
                                                          XianyuChatConversation conversation,
                                                          String accountNote,
                                                          int pageSize,
                                                          String message) {
        ChatMessageRespDTO response = new ChatMessageRespDTO();
        response.setList(List.of());
        response.setTotalCount(0);
        response.setPageNum(request.getPageNum() == null ? 1 : request.getPageNum());
        response.setPageSize(pageSize);
        response.setTotalPage(response.getPageNum());
        response.setNextCursor(request.getCursor());
        response.setHasMore(false);
        response.setConversation(toConversationDto(conversation, accountNote));
        response.setHistoryAvailable(false);
        response.setHistoryMessage(message);
        return response;
    }

    private void mergeCachedProfile(ConversationDTO dto, XianyuChatConversation cached) {
        if (cached == null) return;
        if (dto.getBuyerUserName() == null || dto.getBuyerUserName().isBlank()) {
            dto.setBuyerUserName(cached.getPeerUserName());
        }
        if (dto.getBuyerAvatar() == null || dto.getBuyerAvatar().isBlank()) {
            dto.setBuyerAvatar(cached.getPeerAvatar());
        }
    }

    private boolean shouldFetchProfile(ConversationDTO dto) {
        return userProfileService != null
                && dto.getSessionType() != null
                && PROFILE_SESSION_TYPES.contains(dto.getSessionType())
                && ((dto.getBuyerUserName() == null || dto.getBuyerUserName().isBlank())
                    || (dto.getBuyerAvatar() == null || dto.getBuyerAvatar().isBlank()));
    }

    private String profileWarning(Exception e) {
        String message = e.getMessage();
        if (message != null && message.contains("登录已过期")) {
            return "闲鱼登录已过期，会话已加载但部分用户资料不可用，请重新扫码登录";
        }
        return "部分会话用户资料暂时不可用，已保留会话主数据";
    }

    private XianyuChatConversation toConversationCache(ConversationDTO dto, long syncedAt,
                                                        Long remoteCursor) {
        XianyuChatConversation value = new XianyuChatConversation();
        value.setXianyuAccountId(dto.getAccountId());
        value.setCid(dto.getCid());
        value.setSessionType(dto.getSessionType());
        value.setPeerUserId(dto.getBuyerUserId());
        value.setPeerUserName(dto.getBuyerUserName());
        value.setPeerAvatar(dto.getBuyerAvatar());
        value.setXyGoodsId(dto.getXyGoodsId());
        value.setGoodsTitle(dto.getGoodsTitle());
        value.setLastMessageId(dto.getLastMessageId());
        value.setLastMessage(dto.getLastMessage());
        value.setLastContentType(dto.getLastContentType());
        value.setLastMessageTime(dto.getLastMessageTime());
        value.setUnreadCount(dto.getUnreadCount());
        value.setTopRank(Boolean.TRUE.equals(dto.getPinned()) ? 1L : 0L);
        value.setVisible(dto.getVisible());
        value.setRemoteCursor(remoteCursor);
        value.setSyncedAt(syncedAt);
        return value;
    }

    private ConversationDTO toConversationDto(XianyuChatConversation value, String accountNote) {
        ConversationDTO dto = new ConversationDTO();
        dto.setCid(value.getCid());
        dto.setPnmId(value.getCid());
        dto.setSId(value.getCid());
        dto.setAccountId(value.getXianyuAccountId());
        dto.setAccountNote(accountNote);
        dto.setBuyerUserId(value.getPeerUserId());
        dto.setBuyerUserName(value.getPeerUserName());
        dto.setBuyerAvatar(value.getPeerAvatar());
        dto.setXyGoodsId(value.getXyGoodsId());
        dto.setGoodsTitle(value.getGoodsTitle());
        dto.setLastMessageId(value.getLastMessageId());
        dto.setLastMessage(value.getLastMessage());
        dto.setLastContentType(value.getLastContentType());
        dto.setLastMessageTime(value.getLastMessageTime());
        dto.setUnreadCount(value.getUnreadCount());
        dto.setSessionType(value.getSessionType());
        dto.setPinned(value.getTopRank() != null && value.getTopRank() > 0);
        dto.setVisible(value.getVisible());
        return dto;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }

    private String readableRemoteError(String prefix, Exception e) {
        String detail = e.getMessage();
        return prefix + ": " + (detail == null || detail.isBlank() ? "未知错误" : detail);
    }
}
