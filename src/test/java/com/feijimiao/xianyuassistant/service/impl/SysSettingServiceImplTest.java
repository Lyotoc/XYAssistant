package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.config.rag.DynamicAIChatClientManager;
import com.feijimiao.xianyuassistant.entity.XianyuSysSetting;
import com.feijimiao.xianyuassistant.mapper.XianyuSysSettingMapper;
import com.feijimiao.xianyuassistant.service.bo.SaveSettingReqBO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("系统配置服务单元测试")
class SysSettingServiceImplTest {

    private SysSettingServiceImpl sysSettingService;
    private XianyuSysSettingMapper sysSettingMapper;
    private DynamicAIChatClientManager dynamicAIChatClientManager;

    @BeforeEach
    void setUp() {
        sysSettingService = new SysSettingServiceImpl();
        sysSettingMapper = mock(XianyuSysSettingMapper.class);
        dynamicAIChatClientManager = mock(DynamicAIChatClientManager.class);
        ReflectionTestUtils.setField(sysSettingService, "sysSettingMapper", sysSettingMapper);
        ReflectionTestUtils.setField(sysSettingService, "dynamicAIChatClientManager", dynamicAIChatClientManager);
    }

    @Test
    @DisplayName("getSettingValue命中配置返回值")
    void getSettingValue_found_returnsValue() {
        XianyuSysSetting setting = new XianyuSysSetting();
        setting.setSettingKey("sys_prompt");
        setting.setSettingValue("你是助手");
        when(sysSettingMapper.selectOne(any())).thenReturn(setting);

        String value = sysSettingService.getSettingValue("sys_prompt");

        assertEquals("你是助手", value);
    }

    @Test
    @DisplayName("saveSetting新增配置并持久化")
    void saveSetting_new_persists() {
        when(sysSettingMapper.selectOne(any())).thenReturn(null);

        SaveSettingReqBO req = new SaveSettingReqBO();
        req.setSettingKey("new_key");
        req.setSettingValue("v1");
        req.setSettingDesc("desc");

        sysSettingService.saveSetting(req);

        verify(sysSettingMapper, times(1)).insert(any(XianyuSysSetting.class));
        verify(sysSettingMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("saveSetting变更AI相关配置触发ChatClient重建reload")
    void saveSetting_aiKey_triggersRebuild() {
        when(sysSettingMapper.selectOne(any())).thenReturn(null);

        SaveSettingReqBO req = new SaveSettingReqBO();
        req.setSettingKey("ai_api_key");
        req.setSettingValue("sk-xxx");

        sysSettingService.saveSetting(req);

        verify(dynamicAIChatClientManager, times(1)).forceRebuild();
    }
}