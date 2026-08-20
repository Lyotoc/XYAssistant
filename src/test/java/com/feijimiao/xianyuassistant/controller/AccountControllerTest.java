package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.AccountReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.AddAccountRespDTO;
import com.feijimiao.xianyuassistant.controller.dto.GetAccountListRespDTO;
import com.feijimiao.xianyuassistant.entity.XianyuAccount;
import com.feijimiao.xianyuassistant.mapper.XianyuAccountMapper;
import com.feijimiao.xianyuassistant.service.AccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("账号管理控制器单元测试")
class AccountControllerTest {

    private AccountController accountController;
    private XianyuAccountMapper accountMapper;
    private AccountService accountService;

    @BeforeEach
    void setUp() {
        accountController = new AccountController();
        accountMapper = mock(XianyuAccountMapper.class);
        accountService = mock(AccountService.class);

        ReflectionTestUtils.setField(accountController, "accountMapper", accountMapper);
        ReflectionTestUtils.setField(accountController, "accountService", accountService);
    }

    @Test
    @DisplayName("获取账号列表_返回结果")
    void listAccounts_returns() {
        XianyuAccount account = new XianyuAccount();
        account.setId(1L);
        account.setUnb("unb_123");

        when(accountMapper.selectList(null)).thenReturn(List.of(account));

        ResultObject<GetAccountListRespDTO> result = accountController.getAccountList();
        assertNotNull(result);
        assertEquals(200, result.getCode());
        assertEquals(1, result.getData().getAccounts().size());
        assertEquals("unb_123", result.getData().getAccounts().get(0).getUnb());
    }

    @Test
    @DisplayName("添加账号_调用服务")
    void addAccount_calls() {
        AccountReqDTO reqDTO = new AccountReqDTO();
        reqDTO.setAccountNote("note");
        reqDTO.setUnb("unb_123");
        reqDTO.setCookie("cookie_str");

        when(accountService.saveAccountAndCookie("note", "unb_123", "cookie_str")).thenReturn(100L);

        ResultObject<AddAccountRespDTO> result = accountController.addAccount(reqDTO);
        assertNotNull(result);
        assertEquals(200, result.getCode());
        assertEquals(100L, result.getData().getAccountId());
    }
}
