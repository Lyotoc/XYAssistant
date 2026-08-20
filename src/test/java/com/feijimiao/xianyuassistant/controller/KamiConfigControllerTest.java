package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.KamiItemReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.KamiItemRespDTO;
import com.feijimiao.xianyuassistant.service.KamiConfigService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("卡密配置控制器单元测试")
class KamiConfigControllerTest {

    private KamiConfigController kamiConfigController;
    private KamiConfigService kamiConfigService;

    @BeforeEach
    void setUp() {
        kamiConfigController = new KamiConfigController();
        kamiConfigService = mock(KamiConfigService.class);

        ReflectionTestUtils.setField(kamiConfigController, "kamiConfigService", kamiConfigService);
    }

    @Test
    @DisplayName("查询卡密列表_返回结果")
    void listKami_returns() {
        KamiItemRespDTO item = new KamiItemRespDTO();
        item.setId(100L);
        item.setKamiContent("content");

        when(kamiConfigService.getKamiItemsByConfigId(10L)).thenReturn(ResultObject.success(List.of(item)));

        ResultObject<List<KamiItemRespDTO>> result = kamiConfigController.getKamiItemsByConfigId(10L);
        assertNotNull(result);
        assertEquals(200, result.getCode());
        assertEquals(1, result.getData().size());
        assertEquals("content", result.getData().get(0).getKamiContent());
    }

    @Test
    @DisplayName("重置卡密状态_返回结果")
    void claimKami_returns() {
        when(kamiConfigService.resetKamiItem(100L)).thenReturn(ResultObject.success(null));

        ResultObject<Void> result = kamiConfigController.resetKamiItem(100L);
        assertNotNull(result);
        assertEquals(200, result.getCode());
    }

    @Test
    @DisplayName("添加卡密_调用服务")
    void addKami_calls() {
        KamiItemReqDTO reqDTO = new KamiItemReqDTO();
        reqDTO.setKamiConfigId(10L);
        reqDTO.setKamiContent("new_kami");

        KamiItemRespDTO resp = new KamiItemRespDTO();
        resp.setId(101L);
        when(kamiConfigService.addKamiItem(any(KamiItemReqDTO.class))).thenReturn(ResultObject.success(resp));

        ResultObject<KamiItemRespDTO> result = kamiConfigController.addKamiItem(reqDTO);
        assertNotNull(result);
        assertEquals(200, result.getCode());
        assertEquals(101L, result.getData().getId());
    }
}
