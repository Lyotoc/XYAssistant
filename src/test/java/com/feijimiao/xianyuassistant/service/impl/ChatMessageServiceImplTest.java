package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.controller.dto.MsgListReqDTO;
import com.feijimiao.xianyuassistant.entity.XianyuAccount;
import com.feijimiao.xianyuassistant.entity.XianyuChatMessage;
import com.feijimiao.xianyuassistant.mapper.XianyuAccountMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuChatMessageMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ChatMessageServiceImplTest {

    @Test
    void getMessageList_marksOwnWebSocketMessageAsSelfWithoutFilteringIt() {
        XianyuChatMessageMapper messageMapper = mock(XianyuChatMessageMapper.class);
        XianyuAccountMapper accountMapper = mock(XianyuAccountMapper.class);
        ChatMessageServiceImpl service = new ChatMessageServiceImpl();
        ReflectionTestUtils.setField(service, "chatMessageMapper", messageMapper);
        ReflectionTestUtils.setField(service, "accountMapper", accountMapper);

        XianyuAccount account = new XianyuAccount();
        account.setUnb("2447698040");
        XianyuChatMessage message = new XianyuChatMessage();
        message.setId(1L);
        message.setSenderUserId("2447698040");
        message.setSenderUserName("Jagwire代理");
        message.setMsgContent("[送花]");
        message.setMessageTime(1784439676684L);

        when(accountMapper.selectById(3L)).thenReturn(account);
        when(messageMapper.countMessages(3L, null, null, null)).thenReturn(1);
        when(messageMapper.findMessagesByPage(3L, null, null, null, 20, 0)).thenReturn(List.of(message));

        MsgListReqDTO request = new MsgListReqDTO();
        request.setXianyuAccountId(3L);
        request.setFilterCurrentAccount(false);

        var result = service.getMessageList(request);

        assertEquals(200, result.getCode());
        assertEquals(1, result.getData().getList().size());
        assertTrue(result.getData().getList().get(0).getIsSelf());
        verify(messageMapper).findMessagesByPage(3L, null, null, null, 20, 0);
    }

    @Test
    void getMessageList_filtersByConversationAndGoodsWithPageBoundary() {
        XianyuChatMessageMapper messageMapper = mock(XianyuChatMessageMapper.class);
        XianyuAccountMapper accountMapper = mock(XianyuAccountMapper.class);
        ChatMessageServiceImpl service = new ChatMessageServiceImpl();
        ReflectionTestUtils.setField(service, "chatMessageMapper", messageMapper);
        ReflectionTestUtils.setField(service, "accountMapper", accountMapper);
        when(accountMapper.selectById(3L)).thenReturn(new XianyuAccount());
        when(messageMapper.countMessages(3L, "goods-1", "conversation-1", null)).thenReturn(21);
        when(messageMapper.findMessagesByPage(
                3L, "goods-1", "conversation-1", null, 20, 20)).thenReturn(List.of());

        MsgListReqDTO request = new MsgListReqDTO();
        request.setXianyuAccountId(3L);
        request.setConversationId("conversation-1");
        request.setXyGoodsId("goods-1");
        request.setPageNum(2);
        request.setPageSize(20);

        var result = service.getMessageList(request);

        assertEquals(200, result.getCode());
        assertEquals(2, result.getData().getTotalPage());
        assertTrue(result.getData().getList().isEmpty());
        verify(messageMapper).findMessagesByPage(
                3L, "goods-1", "conversation-1", null, 20, 20);
    }

    @Test
    void getMessageList_conversationGoodsHitIsReturned() {
        XianyuChatMessageMapper messageMapper = mock(XianyuChatMessageMapper.class);
        XianyuAccountMapper accountMapper = mock(XianyuAccountMapper.class);
        ChatMessageServiceImpl service = new ChatMessageServiceImpl();
        ReflectionTestUtils.setField(service, "chatMessageMapper", messageMapper);
        ReflectionTestUtils.setField(service, "accountMapper", accountMapper);
        when(accountMapper.selectById(3L)).thenReturn(new XianyuAccount());
        XianyuChatMessage hit = new XianyuChatMessage();
        hit.setId(9L);
        hit.setSId("conversation-1");
        hit.setXyGoodsId("goods-1");
        when(messageMapper.countMessages(3L, "goods-1", "conversation-1", null)).thenReturn(1);
        when(messageMapper.findMessagesByPage(
                3L, "goods-1", "conversation-1", null, 20, 0)).thenReturn(List.of(hit));

        MsgListReqDTO request = new MsgListReqDTO();
        request.setXianyuAccountId(3L);
        request.setConversationId("conversation-1");
        request.setXyGoodsId("goods-1");

        var result = service.getMessageList(request);

        assertEquals(1, result.getData().getList().size());
        assertEquals("goods-1", result.getData().getList().get(0).getXyGoodsId());
    }
}
