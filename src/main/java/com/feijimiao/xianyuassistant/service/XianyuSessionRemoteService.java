package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.controller.dto.ChatMessageDTO;
import com.feijimiao.xianyuassistant.controller.dto.ConversationDTO;
import com.feijimiao.xianyuassistant.entity.XianyuChatMessage;
import lombok.Value;

import java.util.List;

/**
 * 闲鱼网页 IM 会话协议边界。
 */
public interface XianyuSessionRemoteService {

    ConversationPage fetchConversations(Long accountId, String accountUserId, Long cursor, int pageSize);

    MessagePage fetchMessages(Long accountId, String accountUserId, String cid, Long cursor, int pageSize);

    void markRead(Long accountId, String cid, String lastMessageId);

    @Value
    class ConversationPage {
        List<ConversationDTO> conversations;
        Long nextCursor;
        boolean hasMore;
    }

    @Value
    class MessagePage {
        List<ChatMessageDTO> messages;
        List<XianyuChatMessage> cacheMessages;
        Long nextCursor;
        boolean hasMore;
        boolean historyAvailable;
        String historyMessage;
    }
}
