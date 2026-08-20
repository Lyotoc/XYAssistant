package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.entity.XianyuChatMessage;
import com.feijimiao.xianyuassistant.mapper.XianyuChatMessageMapper;
import com.feijimiao.xianyuassistant.service.AccountService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SentMessageSaveServiceImplTest {

    @Test
    void successfulSendEchoIsStoredAsLocalSentAndNotRealtimeInbound() {
        XianyuChatMessageMapper mapper = mock(XianyuChatMessageMapper.class);
        AccountService accountService = mock(AccountService.class);
        SentMessageSaveServiceImpl service = new SentMessageSaveServiceImpl();
        ReflectionTestUtils.setField(service, "chatMessageMapper", mapper);
        ReflectionTestUtils.setField(service, "accountService", accountService);
        when(accountService.getXianyuUserId(7L)).thenReturn("owner");
        when(mapper.insert(any())).thenReturn(1);

        service.saveManualReply(7L, "c1@goofish", "buyer", "hello", null);

        ArgumentCaptor<XianyuChatMessage> inserted = ArgumentCaptor.forClass(XianyuChatMessage.class);
        verify(mapper).insert(inserted.capture());
        assertEquals(XianyuChatMessage.SOURCE_LOCAL_SENT, inserted.getValue().getMessageSource());
    }
}
