package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.entity.XianyuGoodsSku;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsSkuMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("商品SKU服务单元测试")
class GoodsSkuServiceImplTest {

    private GoodsSkuServiceImpl goodsSkuService;
    private XianyuGoodsSkuMapper goodsSkuMapper;

    @BeforeEach
    void setUp() {
        goodsSkuService = new GoodsSkuServiceImpl();
        goodsSkuMapper = mock(XianyuGoodsSkuMapper.class);
        ReflectionTestUtils.setField(goodsSkuService, "goodsSkuMapper", goodsSkuMapper);
    }

    @Test
    @DisplayName("saveSkus先删除后批量插入")
    void saveSkus_deletesAndInserts() {
        when(goodsSkuMapper.delete(any())).thenReturn(2);

        XianyuGoodsSku sku = new XianyuGoodsSku();
        goodsSkuService.saveSkus("g1", 7L, List.of(sku));

        verify(goodsSkuMapper, times(1)).delete(any());
        verify(goodsSkuMapper, times(1)).insert(any(XianyuGoodsSku.class));
        assertEquals("g1", sku.getXyGoodsId());
        assertEquals(7L, sku.getXianyuAccountId());
    }

    @Test
    @DisplayName("listByXyGoodsId返回对应SKU列表")
    void listByXyGoodsId_returnsList() {
        XianyuGoodsSku s1 = new XianyuGoodsSku();
        s1.setId("1");
        s1.setXyGoodsId("g1");
        XianyuGoodsSku s2 = new XianyuGoodsSku();
        s2.setId("2");
        s2.setXyGoodsId("g1");
        when(goodsSkuMapper.selectList(any())).thenReturn(List.of(s1, s2));

        List<XianyuGoodsSku> result = goodsSkuService.listByXyGoodsId("g1");

        assertEquals(2, result.size());
    }

    @Test
    @DisplayName("countByXyGoodsId返回SKU数量")
    void countByXyGoodsId_returnsCount() {
        when(goodsSkuMapper.selectCount(any())).thenReturn(3L);

        int count = goodsSkuService.countByXyGoodsId("g1");

        assertEquals(3, count);
    }
}