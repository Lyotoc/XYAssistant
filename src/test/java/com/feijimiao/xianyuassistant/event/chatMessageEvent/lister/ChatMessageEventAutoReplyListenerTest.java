package com.feijimiao.xianyuassistant.event.chatMessageEvent.lister;

import com.feijimiao.xianyuassistant.event.chatMessageEvent.ChatMessageData;
import com.feijimiao.xianyuassistant.event.chatMessageEvent.ChatMessageReceivedEvent;
import com.feijimiao.xianyuassistant.service.AccountService;
import com.feijimiao.xianyuassistant.service.AutoReplyDelayService;
import com.feijimiao.xianyuassistant.service.AutoReplyService;
import com.feijimiao.xianyuassistant.service.reply.HumanTakeoverManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.Mockito.*;

@DisplayName("自动回复事件监听器测试")
class ChatMessageEventAutoReplyListenerTest {

    private ChatMessageEventAutoReplyListener listener;
    private AutoReplyDelayService autoReplyDelayService;
    private AccountService accountService;
    private AutoReplyService autoReplyService;
    private HumanTakeoverManager takeoverManager;

    @BeforeEach
    void setUp() {
        listener = new ChatMessageEventAutoReplyListener();
        autoReplyDelayService = mock(AutoReplyDelayService.class);
        accountService = mock(AccountService.class);
        autoReplyService = mock(AutoReplyService.class);
        takeoverManager = mock(HumanTakeoverManager.class);

        ReflectionTestUtils.setField(listener, "autoReplyDelayService", autoReplyDelayService);
        ReflectionTestUtils.setField(listener, "accountService", accountService);
        ReflectionTestUtils.setField(listener, "autoReplyService", autoReplyService);
        ReflectionTestUtils.setField(listener, "takeoverManager", takeoverManager);
    }

    @Test
    @DisplayName("非文本消息 - 跳过自动回复")
    void onEvent_nonTextMessage_skipped() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setContentType(32); // System message
        data.setMsgContent("System notification");

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);
        listener.handleChatMessageReceived(event);

        verifyNoInteractions(autoReplyDelayService);
    }

    @Test
    @DisplayName("自己发送的消息 - 跳过自动回复")
    void onEvent_ownMessage_skipped() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setContentType(1);
        data.setSenderUserId("user_seller");
        data.setMsgContent("Hello Buyer");

        when(accountService.getXianyuUserId(1L)).thenReturn("user_seller");

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);
        listener.handleChatMessageReceived(event);

        verifyNoInteractions(autoReplyDelayService);
    }

    @Test
    @DisplayName("缺少上下文（商品ID/会话ID/内容为空/人工接管） - 跳过自动回复")
    void onEvent_missingContext_skipped() {
        // Case 1: Missing goods ID
        ChatMessageData data1 = new ChatMessageData();
        data1.setXianyuAccountId(1L);
        data1.setContentType(1);
        data1.setSenderUserId("user_buyer");
        data1.setMsgContent("Hello");
        data1.setXyGoodsId(null);
        data1.setSId("session_001");

        when(accountService.getXianyuUserId(1L)).thenReturn("user_seller");

        listener.handleChatMessageReceived(new ChatMessageReceivedEvent(this, data1));
        verifyNoInteractions(autoReplyDelayService);

        // Case 2: Content is empty
        ChatMessageData data2 = new ChatMessageData();
        data2.setXianyuAccountId(1L);
        data2.setContentType(1);
        data2.setSenderUserId("user_buyer");
        data2.setMsgContent("   ");
        data2.setXyGoodsId("xy_001");
        data2.setSId("session_001");

        listener.handleChatMessageReceived(new ChatMessageReceivedEvent(this, data2));
        verifyNoInteractions(autoReplyDelayService);

        // Case 3: Conversation taken over by human
        ChatMessageData data3 = new ChatMessageData();
        data3.setXianyuAccountId(1L);
        data3.setContentType(1);
        data3.setSenderUserId("user_buyer");
        data3.setMsgContent("Hello");
        data3.setXyGoodsId("xy_001");
        data3.setSId("session_001");

        when(takeoverManager.isTakenOver(1L, "session_001")).thenReturn(true);

        listener.handleChatMessageReceived(new ChatMessageReceivedEvent(this, data3));
        verifyNoInteractions(autoReplyDelayService);
    }

    @Test
    @DisplayName("自动回复功能未开启 - 跳过自动回复")
    void onEvent_featureDisabled_skipped() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setContentType(1);
        data.setSenderUserId("user_buyer");
        data.setMsgContent("Hello");
        data.setXyGoodsId("xy_001");
        data.setSId("session_001");

        when(accountService.getXianyuUserId(1L)).thenReturn("user_seller");
        when(takeoverManager.isTakenOver(1L, "session_001")).thenReturn(false);
        when(autoReplyService.isAutoReplyEnabled(1L, "xy_001")).thenReturn(false);

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);
        listener.handleChatMessageReceived(event);

        verifyNoInteractions(autoReplyDelayService);
    }

    @Test
    @DisplayName("合法的买家消息且功能开启 - 调度延迟回复任务")
    void onEvent_validInput_schedulesDelayedReply() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setContentType(1);
        data.setSenderUserId("user_buyer");
        data.setMsgContent("Hello");
        data.setXyGoodsId("xy_001");
        data.setSId("session_001");

        when(accountService.getXianyuUserId(1L)).thenReturn("user_seller");
        when(takeoverManager.isTakenOver(1L, "session_001")).thenReturn(false);
        when(autoReplyService.isAutoReplyEnabled(1L, "xy_001")).thenReturn(true);

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);
        listener.handleChatMessageReceived(event);

        verify(autoReplyDelayService).submitDelayTask(data);
    }
}
