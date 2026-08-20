package com.feijimiao.xianyuassistant.event.chatMessageEvent.lister;

import com.feijimiao.xianyuassistant.event.chatMessageEvent.ChatMessageData;
import com.feijimiao.xianyuassistant.event.chatMessageEvent.ChatMessageReceivedEvent;
import com.feijimiao.xianyuassistant.service.AccountService;
import com.feijimiao.xianyuassistant.service.AutoReplyDelayService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.Mockito.*;

@DisplayName("人工干预事件监听器测试")
class ChatMessageEventHumanInterventionListenerTest {

    private ChatMessageEventHumanInterventionListener listener;
    private AutoReplyDelayService autoReplyDelayService;
    private AccountService accountService;

    @BeforeEach
    void setUp() {
        listener = new ChatMessageEventHumanInterventionListener();
        autoReplyDelayService = mock(AutoReplyDelayService.class);
        accountService = mock(AccountService.class);

        ReflectionTestUtils.setField(listener, "autoReplyDelayService", autoReplyDelayService);
        ReflectionTestUtils.setField(listener, "accountService", accountService);
    }

    @Test
    @DisplayName("非用户/非文本消息 - 跳过人工接管处理")
    void onEvent_nonTextMessage_skipped() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setContentType(32); // System message

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);
        listener.handleChatMessageReceived(event);

        verifyNoInteractions(autoReplyDelayService);
    }

    @Test
    @DisplayName("检测到卖家手动回复 - 成功触发并记录人工干预接管")
    void onEvent_sellerMessage_recordsIntervention() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setContentType(1);
        data.setSenderUserId("user_seller");
        data.setXyGoodsId("xy_001");
        data.setSId("session_001");
        data.setMsgContent("I will help you manual");

        when(accountService.getXianyuUserId(1L)).thenReturn("user_seller");

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);
        listener.handleChatMessageReceived(event);

        verify(autoReplyDelayService).recordSellerManualReply(1L, "xy_001", "session_001");
    }

    @Test
    @DisplayName("卖家回复但缺少商品ID/会话ID - 跳过人工接管")
    void onEvent_missingSession_skipped() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setContentType(1);
        data.setSenderUserId("user_seller");
        data.setXyGoodsId(null); // Missing goods ID
        data.setSId("session_001");

        when(accountService.getXianyuUserId(1L)).thenReturn("user_seller");

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);
        listener.handleChatMessageReceived(event);

        verifyNoInteractions(autoReplyDelayService);
    }

    @Test
    @DisplayName("查询账号闲鱼ID抛出异常 - 捕获异常并吞掉")
    void onEvent_accountLookupError_loggedAndSwallowed() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setContentType(1);
        data.setSenderUserId("user_seller");

        when(accountService.getXianyuUserId(1L)).thenThrow(new RuntimeException("Lookup db failed"));

        ChatMessageReceivedEvent event = new ChatMessageReceivedEvent(this, data);

        // Verification that no exception is thrown to caller
        listener.handleChatMessageReceived(event);

        verifyNoInteractions(autoReplyDelayService);
    }
}
