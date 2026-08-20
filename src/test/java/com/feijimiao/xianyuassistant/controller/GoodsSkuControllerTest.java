package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.entity.*;
import com.feijimiao.xianyuassistant.service.*;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GoodsSkuControllerTest {
    private GoodsSkuController controller; private GoodsSkuService skuService; private GoodsSkuPropertyService propertyService;
    @BeforeEach void setUp() { controller = new GoodsSkuController(); skuService = mock(GoodsSkuService.class); propertyService = mock(GoodsSkuPropertyService.class); ReflectionTestUtils.setField(controller,"goodsSkuService",skuService); ReflectionTestUtils.setField(controller,"goodsSkuPropertyService",propertyService); }
    @Test @DisplayName("按商品编号查询 SKU 列表") void listByGoodsId_returnsList() {
        XianyuGoodsSku sku = new XianyuGoodsSku(); when(skuService.listByXyGoodsId("g1")).thenReturn(List.of(sku)); assertSame(sku, controller.listByGoodsId("g1").getData().get(0));
    }
    @Test @DisplayName("查询 SKU 详情同时返回 SKU 与属性") void skuDetail_returnsSkuAndProperties() {
        XianyuGoodsSku sku = new XianyuGoodsSku(); XianyuGoodsSkuProperty property = new XianyuGoodsSkuProperty(); when(skuService.listByXyGoodsId("g1")).thenReturn(List.of(sku)); when(propertyService.listByXyGoodsId("g1")).thenReturn(List.of(property));
        assertEquals(List.of(property), controller.skuDetail("g1").getData().get("propertyList"));
    }
}
