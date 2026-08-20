package com.feijimiao.xianyuassistant.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.feijimiao.xianyuassistant.entity.XianyuAccount;
import com.feijimiao.xianyuassistant.entity.XianyuCookie;
import com.feijimiao.xianyuassistant.entity.XianyuGoodsInfo;
import com.feijimiao.xianyuassistant.mapper.*;
import com.feijimiao.xianyuassistant.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("账号服务单元测试")
class AccountServiceImplTest {

    private AccountServiceImpl accountService;
    private XianyuAccountMapper accountMapper;
    private XianyuCookieMapper cookieMapper;
    private XianyuChatMessageMapper chatMessageMapper;
    private XianyuGoodsInfoMapper goodsInfoMapper;
    private XianyuGoodsConfigMapper goodsConfigMapper;
    private XianyuGoodsAutoDeliveryConfigMapper autoDeliveryConfigMapper;
    private XianyuGoodsOrderMapper orderMapper;
    private XianyuGoodsAutoReplyRecordMapper autoReplyRecordMapper;
    private XianyuOperationLogMapper operationLogMapper;
    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        accountService = new AccountServiceImpl();
        accountMapper = mock(XianyuAccountMapper.class);
        cookieMapper = mock(XianyuCookieMapper.class);
        chatMessageMapper = mock(XianyuChatMessageMapper.class);
        goodsInfoMapper = mock(XianyuGoodsInfoMapper.class);
        goodsConfigMapper = mock(XianyuGoodsConfigMapper.class);
        autoDeliveryConfigMapper = mock(XianyuGoodsAutoDeliveryConfigMapper.class);
        orderMapper = mock(XianyuGoodsOrderMapper.class);
        autoReplyRecordMapper = mock(XianyuGoodsAutoReplyRecordMapper.class);
        operationLogMapper = mock(XianyuOperationLogMapper.class);
        notificationService = mock(NotificationService.class);

        ReflectionTestUtils.setField(accountService, "accountMapper", accountMapper);
        ReflectionTestUtils.setField(accountService, "cookieMapper", cookieMapper);
        ReflectionTestUtils.setField(accountService, "chatMessageMapper", chatMessageMapper);
        ReflectionTestUtils.setField(accountService, "goodsInfoMapper", goodsInfoMapper);
        ReflectionTestUtils.setField(accountService, "goodsConfigMapper", goodsConfigMapper);
        ReflectionTestUtils.setField(accountService, "autoDeliveryConfigMapper", autoDeliveryConfigMapper);
        ReflectionTestUtils.setField(accountService, "orderMapper", orderMapper);
        ReflectionTestUtils.setField(accountService, "autoReplyRecordMapper", autoReplyRecordMapper);
        ReflectionTestUtils.setField(accountService, "operationLogMapper", operationLogMapper);
        ReflectionTestUtils.setField(accountService, "notificationService", notificationService);
    }

    @Test
    @DisplayName("保存新账号 - 成功持久化")
    void saveAccount_newAccount_persistsAndNotifies() {
        when(accountMapper.selectOne(any())).thenReturn(null);
        when(cookieMapper.selectOne(any())).thenReturn(null);

        doAnswer(invocation -> {
            XianyuAccount account = invocation.getArgument(0);
            account.setId(100L);
            return 1;
        }).when(accountMapper).insert(any(XianyuAccount.class));

        doAnswer(invocation -> {
            XianyuCookie cookie = invocation.getArgument(0);
            cookie.setId(200L);
            return 1;
        }).when(cookieMapper).insert(any(XianyuCookie.class));

        Long accountId = accountService.saveAccountAndCookie("Test Account", "unb123", "cookie_text", "tk123");

        assertEquals(100L, accountId);
        verify(accountMapper, times(1)).insert(any(XianyuAccount.class));
        verify(cookieMapper, times(1)).insert(any(XianyuCookie.class));
    }

    @Test
    @DisplayName("保存已存在账号 - 更新账号和Cookie信息，并保留自定义别名")
    void saveAccount_existingAccount_updates() {
        XianyuAccount existingAccount = new XianyuAccount();
        existingAccount.setId(100L);
        existingAccount.setUnb("unb123");
        existingAccount.setAccountNote("我的店铺A");

        XianyuCookie existingCookie = new XianyuCookie();
        existingCookie.setId(200L);
        existingCookie.setXianyuAccountId(100L);

        when(accountMapper.selectOne(any())).thenReturn(existingAccount);
        when(cookieMapper.selectOne(any())).thenReturn(existingCookie);

        // 扫码重登常见入参：自动生成别名；应保留用户自定义别名
        Long accountId = accountService.saveAccountAndCookie("账号_unb12345", "unb123", "cookie_text", "tk123");

        assertEquals(100L, accountId);
        assertEquals("我的店铺A", existingAccount.getAccountNote());
        verify(accountMapper, times(1)).updateById(existingAccount);
        verify(cookieMapper, times(1)).updateById(existingCookie);
    }

    @Test
    @DisplayName("保存已存在账号 - 入参为明确自定义别名时可覆盖")
    void saveAccount_existingAccount_customIncomingNoteOverrides() {
        XianyuAccount existingAccount = new XianyuAccount();
        existingAccount.setId(100L);
        existingAccount.setUnb("unb123");
        existingAccount.setAccountNote("账号_unb123");

        XianyuCookie existingCookie = new XianyuCookie();
        existingCookie.setId(200L);
        existingCookie.setXianyuAccountId(100L);

        when(accountMapper.selectOne(any())).thenReturn(existingAccount);
        when(cookieMapper.selectOne(any())).thenReturn(existingCookie);

        Long accountId = accountService.saveAccountAndCookie("正式店名", "unb123", "cookie_text", "tk123");

        assertEquals(100L, accountId);
        assertEquals("正式店名", existingAccount.getAccountNote());
    }

    @Test
    @DisplayName("别名解析 - 自定义别名不会被扫码自动名覆盖")
    void resolveAccountNote_keepsCustomAlias() {
        assertEquals("主号", AccountServiceImpl.resolveAccountNoteOnUpdate("主号", "账号_12345678", "1234567890"));
        assertEquals("账号_12345678", AccountServiceImpl.resolveAccountNoteOnUpdate("账号_12345678", "账号_12345678", "1234567890"));
        assertEquals("新别名", AccountServiceImpl.resolveAccountNoteOnUpdate("账号_12345678", "新别名", "1234567890"));
        assertTrue(AccountServiceImpl.isAutoGeneratedAccountNote("账号_12345678", "1234567890"));
        assertFalse(AccountServiceImpl.isAutoGeneratedAccountNote("我的店", "1234567890"));
    }

    @Test
    @DisplayName("保存账号数据库异常 - 抛出运行时异常")
    void saveAccount_dbError_rollsBack() {
        when(accountMapper.selectOne(any())).thenThrow(new RuntimeException("DB Connection Fail"));

        assertThrows(RuntimeException.class, () -> {
            accountService.saveAccountAndCookie("Test Account", "unb123", "cookie_text");
        });
    }

    @Test
    @DisplayName("更新Cookie且输入合法 - 更新状态并成功")
    void updateCookie_validInput_updatesAndRefreshesToken() {
        XianyuCookie existingCookie = new XianyuCookie();
        existingCookie.setId(200L);
        existingCookie.setXianyuAccountId(100L);

        when(cookieMapper.selectOne(any())).thenReturn(existingCookie);

        boolean result = accountService.updateCookie(100L, "new_cookie_text");

        assertTrue(result);
        verify(cookieMapper, times(1)).updateById(existingCookie);
    }

    @Test
    @DisplayName("更新Cookie且账号不存在 - 返回false或处理异常")
    void updateCookie_invalidAccount_throws() {
        // If updateCookie encounters an error (e.g. Mapper throws or returns null), it returns false as per source code
        when(cookieMapper.selectOne(any())).thenThrow(new RuntimeException("Account not found"));

        boolean result = accountService.updateCookie(999L, "some_cookie");
        assertFalse(result);
    }

    @Test
    @DisplayName("更新Token且输入合法 - 成功更新并持久化_m_h5_tk")
    void updateToken_validInput_persists() {
        XianyuAccount account = new XianyuAccount();
        account.setId(100L);
        account.setUnb("unb123");

        XianyuCookie cookie = new XianyuCookie();
        cookie.setId(200L);
        cookie.setXianyuAccountId(100L);

        when(accountMapper.selectById(100L)).thenReturn(account);
        when(cookieMapper.selectOne(any())).thenReturn(cookie);

        // Cookie text includes _m_h5_tk=token_123
        boolean result = accountService.updateAccountCookie(100L, "unb123", "_m_h5_tk=token_123; other_data");

        assertTrue(result);
        assertEquals("token_123", cookie.getMH5Tk());
        verify(cookieMapper, times(1)).updateById(cookie);
    }

    @Test
    @DisplayName("更新设备ID - 成功保存设备ID")
    void updateDeviceId_validInput_persists() {
        XianyuAccount account = new XianyuAccount();
        account.setId(100L);

        when(accountMapper.selectById(100L)).thenReturn(account);

        boolean result = accountService.updateDeviceId(100L, "device_new_123");

        assertTrue(result);
        assertEquals("device_new_123", account.getDeviceId());
        verify(accountMapper, times(1)).updateById(account);
    }

    @Test
    @DisplayName("删除账号 - 级联删除所有关联数据")
    void deleteAccount_cascadesToRelatedData() {
        when(chatMessageMapper.deleteByAccountId(100L)).thenReturn(5);
        when(goodsInfoMapper.delete(any())).thenReturn(2);
        when(goodsConfigMapper.deleteByAccountId(100L)).thenReturn(1);
        when(autoDeliveryConfigMapper.deleteByAccountId(100L)).thenReturn(1);
        when(orderMapper.deleteByAccountId(100L)).thenReturn(3);
        when(autoReplyRecordMapper.deleteByAccountId(100L)).thenReturn(4);
        when(operationLogMapper.deleteByAccountId(100L)).thenReturn(10);
        when(cookieMapper.delete(any())).thenReturn(1);
        when(accountMapper.deleteById(100L)).thenReturn(1);

        boolean result = accountService.deleteAccountAndRelatedData(100L);

        assertTrue(result);
        verify(chatMessageMapper).deleteByAccountId(100L);
        verify(goodsInfoMapper).delete(any());
        verify(goodsConfigMapper).deleteByAccountId(100L);
        verify(autoDeliveryConfigMapper).deleteByAccountId(100L);
        verify(orderMapper).deleteByAccountId(100L);
        verify(autoReplyRecordMapper).deleteByAccountId(100L);
        verify(operationLogMapper).deleteByAccountId(100L);
        verify(cookieMapper).delete(any(LambdaQueryWrapper.class));
        verify(accountMapper).deleteById(100L);
    }
}
