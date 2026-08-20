package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.controller.dto.SendTextMessageReqDTO;
import com.feijimiao.xianyuassistant.entity.XianyuAccount;
import com.feijimiao.xianyuassistant.entity.XianyuChatConversation;
import com.feijimiao.xianyuassistant.mapper.XianyuAccountMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuChatConversationMapper;
import com.feijimiao.xianyuassistant.service.WebSocketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ChatSendOwnershipTest {
    private ChatSendServiceImpl service;
    private WebSocketService webSocketService;
    private XianyuAccountMapper accountMapper;
    private XianyuChatConversationMapper conversationMapper;

    @BeforeEach
    void setUp() {
        service = new ChatSendServiceImpl();
        webSocketService = mock(WebSocketService.class);
        accountMapper = mock(XianyuAccountMapper.class);
        conversationMapper = mock(XianyuChatConversationMapper.class);
        ReflectionTestUtils.setField(service, "webSocketService", webSocketService);
        ReflectionTestUtils.setField(service, "accountMapper", accountMapper);
        ReflectionTestUtils.setField(service, "conversationMapper", conversationMapper);
        XianyuAccount account = new XianyuAccount();
        account.setId(7L);
        when(accountMapper.selectById(7L)).thenReturn(account);
    }

    @Test
    void arbitraryAccountConversationCannotSend() {
        SendTextMessageReqDTO request = request();
        when(conversationMapper.findByAccountIdAndCid(7L, "foreign@goofish")).thenReturn(null);

        var result = service.sendTextMessage(request);

        assertEquals(403, result.getCode());
        verifyNoInteractions(webSocketService);
    }

    @Test
    void peerMustMatchConversationBeforeRemoteSend() {
        SendTextMessageReqDTO request = request();
        XianyuChatConversation conversation = new XianyuChatConversation();
        conversation.setSessionType(1);
        conversation.setPeerUserId("different");
        when(conversationMapper.findByAccountIdAndCid(7L, "foreign@goofish"))
                .thenReturn(conversation);

        var result = service.sendTextMessage(request);

        assertEquals(403, result.getCode());
        verifyNoInteractions(webSocketService);
    }

    @Test
    void systemConversationCannotUseOrdinarySendProtocol() {
        SendTextMessageReqDTO request = request();
        XianyuChatConversation conversation = new XianyuChatConversation();
        conversation.setSessionType(23);
        conversation.setPeerUserId("buyer");
        when(conversationMapper.findByAccountIdAndCid(7L, "foreign@goofish"))
                .thenReturn(conversation);

        var result = service.sendTextMessage(request);

        assertEquals(422, result.getCode());
        verifyNoInteractions(webSocketService);
    }

    private SendTextMessageReqDTO request() {
        SendTextMessageReqDTO request = new SendTextMessageReqDTO();
        request.setAccountId(7L);
        request.setCid("foreign@goofish");
        request.setToId("buyer");
        request.setText("hello");
        return request;
    }
}
