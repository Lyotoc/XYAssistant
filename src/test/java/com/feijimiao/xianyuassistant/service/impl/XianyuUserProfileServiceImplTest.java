package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.service.AccountService;
import com.feijimiao.xianyuassistant.service.XianyuMtopClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class XianyuUserProfileServiceImplTest {
    private AccountService accountService;
    private XianyuMtopClient mtopClient;
    private XianyuUserProfileServiceImpl service;

    @BeforeEach
    void setUp() {
        accountService = mock(AccountService.class);
        mtopClient = mock(XianyuMtopClient.class);
        service = new XianyuUserProfileServiceImpl();
        ReflectionTestUtils.setField(service, "accountService", accountService);
        ReflectionTestUtils.setField(service, "mtopClient", mtopClient);
        when(accountService.getCookieByAccountId(7L)).thenReturn("test-cookie");
    }

    @Test
    void successParsesProfileAndUsesVersionFour() {
        when(mtopClient.call(anyString(), eq("4.0"), anyMap(), eq("test-cookie")))
                .thenReturn("""
                        {"ret":["SUCCESS::调用成功"],"data":{"userInfo":{
                          "fishNick":"买家","nick":"encrypted","logo":"https://img.example/avatar.png"
                        }}}
                        """);

        var result = service.fetchPeerProfile(7L, "123@goofish", 1);

        assertEquals("买家", result.getName());
        assertEquals("https://img.example/avatar.png", result.getAvatar());
        verify(mtopClient).call(eq("mtop.taobao.idlemessage.pc.user.query"), eq("4.0"),
                argThat(data -> data.get("sessionId").equals("123")
                        && data.get("sessionType").equals(1)
                        && data.get("isOwner").equals(false)),
                eq("test-cookie"));
    }

    @Test
    void capturedNonChatSessionTypesUseTypeTen() {
        when(mtopClient.call(anyString(), anyString(), anyMap(), anyString()))
                .thenReturn("""
                        {"ret":["SUCCESS::调用成功"],"data":{"userInfo":{
                          "fishNick":"系统会话","logo":"avatar"
                        }}}
                        """);

        service.fetchPeerProfile(7L, "session-3@goofish", 3);
        service.fetchPeerProfile(7L, "session-24@goofish", 24);

        verify(mtopClient, times(2)).call(anyString(), eq("4.0"),
                argThat(data -> data.get("type").equals(10)
                        && data.get("isOwner").equals(false)),
                eq("test-cookie"));
    }

    @Test
    void unsupportedSessionTypeIsRejectedBeforeRemoteCall() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.fetchPeerProfile(7L, "system@goofish", 23));

        assertTrue(error.getMessage().contains("HAR 未覆盖"));
        verifyNoInteractions(mtopClient);
        verifyNoInteractions(accountService);
    }

    @Test
    void http200WithFailedRetIsBusinessFailure() {
        when(mtopClient.call(anyString(), anyString(), anyMap(), anyString()))
                .thenReturn("{\"ret\":[\"FAIL_BIZ_DENIED::无权限\"],\"data\":{}}");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.fetchPeerProfile(7L, "123@goofish", 1));

        assertTrue(error.getMessage().contains("FAIL_BIZ_DENIED"));
    }

    @Test
    void nullAndMalformedResponsesAreReadableFailures() {
        when(mtopClient.call(anyString(), anyString(), anyMap(), anyString()))
                .thenReturn(null)
                .thenReturn("{broken");

        assertTrue(assertThrows(IllegalStateException.class,
                () -> service.fetchPeerProfile(7L, "123@goofish", 1))
                .getMessage().contains("网络请求失败"));
        assertTrue(assertThrows(IllegalStateException.class,
                () -> service.fetchPeerProfile(7L, "123@goofish", 1))
                .getMessage().contains("JSON"));
    }
}
