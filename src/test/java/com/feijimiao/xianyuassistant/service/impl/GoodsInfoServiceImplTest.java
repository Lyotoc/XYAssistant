package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.controller.dto.ItemDTO;
import com.feijimiao.xianyuassistant.entity.XianyuGoodsInfo;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsInfoMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("商品信息服务单元测试")
class GoodsInfoServiceImplTest {

    private GoodsInfoServiceImpl goodsInfoService;
    private XianyuGoodsInfoMapper goodsInfoMapper;

    @BeforeEach
    void setUp() {
        goodsInfoService = new GoodsInfoServiceImpl();
        goodsInfoMapper = mock(XianyuGoodsInfoMapper.class);
        ReflectionTestUtils.setField(goodsInfoService, "goodsInfoMapper", goodsInfoMapper);
    }

    private ItemDTO newItem(String itemId) {
        ItemDTO item = new ItemDTO();
        item.setItemStatus(0);
        item.setDetailUrl("https://goofish.com/item/" + itemId);
        ItemDTO.DetailParams dp = new ItemDTO.DetailParams();
        dp.setItemId(itemId);
        dp.setTitle("测试商品" + itemId);
        dp.setPicUrl("https://pic/" + itemId);
        dp.setImageInfos("[]");
        item.setDetailParams(dp);
        ItemDTO.PriceInfo price = new ItemDTO.PriceInfo();
        price.setPrice("99.9");
        item.setPriceInfo(price);
        return item;
    }

    @Test
    @DisplayName("saveOrUpdate新增商品成功持久化")
    void saveOrUpdateGoodsInfo_new_persists() {
        when(goodsInfoMapper.selectOne(any())).thenReturn(null);
        when(goodsInfoMapper.insert(any(XianyuGoodsInfo.class))).thenReturn(1);

        boolean ok = goodsInfoService.saveOrUpdateGoodsInfo(newItem("12345"), 7L);

        assertTrue(ok);
        verify(goodsInfoMapper, times(1)).insert(any(XianyuGoodsInfo.class));
        verify(goodsInfoMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("saveOrUpdate更新商品时保留本地内部备注(同步不会清掉)")
    void saveOrUpdateGoodsInfo_update_preservesExistingRemark() {
        // 模拟本地已有商品,带卖家填写的内部备注
        XianyuGoodsInfo existing = new XianyuGoodsInfo();
        existing.setId(42L);
        existing.setXyGoodId("12345");
        existing.setTitle("旧标题");
        existing.setRemark("内部备注-保留");
        when(goodsInfoMapper.selectOne(any())).thenReturn(existing);
        when(goodsInfoMapper.updateById(any(XianyuGoodsInfo.class))).thenReturn(1);

        boolean ok = goodsInfoService.saveOrUpdateGoodsInfo(newItem("12345"), 7L);

        assertTrue(ok);
        verify(goodsInfoMapper, times(1)).updateById(any(XianyuGoodsInfo.class));
        verify(goodsInfoMapper, never()).insert(any(XianyuGoodsInfo.class));

        // 抓出 updateById 的入参,断言 remark 被原样保留
        ArgumentCaptor<XianyuGoodsInfo> captor = ArgumentCaptor.forClass(XianyuGoodsInfo.class);
        verify(goodsInfoMapper).updateById(captor.capture());
        XianyuGoodsInfo updated = captor.getValue();
        assertEquals(42L, updated.getId(), "应复用现有 id");
        assertEquals("12345", updated.getXyGoodId());
        assertEquals("测试商品12345", updated.getTitle(), "标题应来自闲鱼接口快照");
        assertEquals("内部备注-保留", updated.getRemark(), "本地备注必须被保留,不能被闲鱼接口冲掉");
    }

    @Test
    @DisplayName("getByXyGoodId命中返回商品信息")
    void getByXyGoodId_found_returnsGoods() {
        XianyuGoodsInfo info = new XianyuGoodsInfo();
        info.setId(1L);
        info.setXyGoodId("999");
        info.setTitle("命中商品");
        when(goodsInfoMapper.selectOne(any())).thenReturn(info);

        XianyuGoodsInfo result = goodsInfoService.getByXyGoodId("999");

        assertNotNull(result);
        assertEquals("999", result.getXyGoodId());
        assertEquals("命中商品", result.getTitle());
    }

    @Test
    @DisplayName("listByStatus按状态返回商品列表")
    void listByStatus_returnsList() {
        XianyuGoodsInfo g = new XianyuGoodsInfo();
        g.setId(1L);
        g.setStatus(0);
        when(goodsInfoMapper.selectList(any())).thenReturn(List.of(g));

        List<XianyuGoodsInfo> list = goodsInfoService.listByStatus(0);

        assertEquals(1, list.size());
        assertEquals(0, list.get(0).getStatus());
    }

    @Test
    @DisplayName("updateStatus按商品和账号更新为已下架")
    void updateStatus_ownedGoods_updates() {
        XianyuGoodsInfo existing = new XianyuGoodsInfo();
        existing.setId(1L);
        existing.setXyGoodId("999");
        existing.setXianyuAccountId(7L);
        existing.setStatus(0);
        when(goodsInfoMapper.selectOne(any())).thenReturn(existing);
        when(goodsInfoMapper.updateById(existing)).thenReturn(1);

        assertTrue(goodsInfoService.updateStatus(7L, "999", XianyuGoodsInfo.STATUS_OFF_SHELF));
        assertEquals(XianyuGoodsInfo.STATUS_OFF_SHELF, existing.getStatus());
        verify(goodsInfoMapper).updateById(existing);
    }
}
