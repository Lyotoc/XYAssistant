package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.KamiItemReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.KamiItemRespDTO;
import com.feijimiao.xianyuassistant.entity.XianyuKamiConfig;
import com.feijimiao.xianyuassistant.entity.XianyuKamiItem;
import com.feijimiao.xianyuassistant.mapper.XianyuKamiConfigMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuKamiItemMapper;
import com.feijimiao.xianyuassistant.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("卡密配置服务单元测试")
class KamiConfigServiceImplTest {

    private KamiConfigServiceImpl kamiConfigService;
    private XianyuKamiConfigMapper kamiConfigMapper;
    private XianyuKamiItemMapper kamiItemMapper;
    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        kamiConfigService = new KamiConfigServiceImpl();
        kamiConfigMapper = mock(XianyuKamiConfigMapper.class);
        kamiItemMapper = mock(XianyuKamiItemMapper.class);
        notificationService = mock(NotificationService.class);

        ReflectionTestUtils.setField(kamiConfigService, "kamiConfigMapper", kamiConfigMapper);
        ReflectionTestUtils.setField(kamiConfigService, "kamiItemMapper", kamiItemMapper);
        ReflectionTestUtils.setField(kamiConfigService, "notificationService", notificationService);
    }

    @Test
    @DisplayName("索取卡密_有库存_返回卡密")
    void claimKami_inStock_returns() {
        XianyuKamiConfig config = new XianyuKamiConfig();
        config.setId(10L);
        config.setTotalCount(5);
        config.setUsedCount(1);
        when(kamiConfigMapper.selectById(10L)).thenReturn(config);

        XianyuKamiItem item = new XianyuKamiItem();
        item.setId(100L);
        item.setKamiContent("kami_content_123");
        when(kamiItemMapper.findNextUnused(10L)).thenReturn(item);
        when(kamiItemMapper.markUsed(100L, "order_123")).thenReturn(1);

        XianyuKamiItem result = kamiConfigService.acquireKami(10L, "order_123");
        assertNotNull(result);
        assertEquals("kami_content_123", result.getKamiContent());
    }

    @Test
    @DisplayName("索取卡密_无库存_返回空")
    void claimKami_outOfStock_returnsNull() {
        XianyuKamiConfig config = new XianyuKamiConfig();
        config.setId(10L);
        config.setTotalCount(5);
        config.setUsedCount(5);
        when(kamiConfigMapper.selectById(10L)).thenReturn(config);
        when(kamiItemMapper.findNextUnused(10L)).thenReturn(null);

        XianyuKamiItem result = kamiConfigService.acquireKami(10L, "order_123");
        assertNull(result);
    }

    @Test
    @DisplayName("查询卡密列表_分页_返回列表")
    void listKami_paged_returns() {
        XianyuKamiItem item1 = new XianyuKamiItem();
        item1.setId(100L);
        item1.setKamiContent("content1");
        XianyuKamiItem item2 = new XianyuKamiItem();
        item2.setId(101L);
        item2.setKamiContent("content2");

        when(kamiItemMapper.findByConfigId(10L)).thenReturn(List.of(item1, item2));

        ResultObject<List<KamiItemRespDTO>> result = kamiConfigService.getKamiItemsByConfigId(10L);
        assertNotNull(result);
        assertEquals(200, result.getCode());
        assertEquals(2, result.getData().size());
        assertEquals("content1", result.getData().get(0).getKamiContent());
    }

    @Test
    @DisplayName("添加卡密_合法输入_持久化")
    void addKami_validInput_persists() {
        XianyuKamiConfig config = new XianyuKamiConfig();
        config.setId(10L);
        when(kamiConfigMapper.selectById(10L)).thenReturn(config);
        when(kamiItemMapper.countByConfigId(10L)).thenReturn(5);

        KamiItemReqDTO reqDTO = new KamiItemReqDTO();
        reqDTO.setKamiConfigId(10L);
        reqDTO.setKamiContent("new_kami_content");

        ResultObject<KamiItemRespDTO> result = kamiConfigService.addKamiItem(reqDTO);
        assertNotNull(result);
        assertEquals(200, result.getCode());
        verify(kamiItemMapper).insert(any(XianyuKamiItem.class));
    }
}
