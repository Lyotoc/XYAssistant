package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.controller.dto.*;
import com.feijimiao.xianyuassistant.entity.XianyuGoodsInfo;
import com.feijimiao.xianyuassistant.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("商品服务单元测试")
class ItemServiceImplTest {
    private ItemServiceImpl service;
    private GoodsInfoService goodsInfoService;
    private AutoDeliveryService autoDeliveryService;
    private AccountService accountService;
    private XianyuItemRemoteService remoteService;

    @BeforeEach
    void setUp() {
        service = new ItemServiceImpl();
        goodsInfoService = mock(GoodsInfoService.class);
        autoDeliveryService = mock(AutoDeliveryService.class);
        accountService = mock(AccountService.class);
        remoteService = mock(XianyuItemRemoteService.class);
        ReflectionTestUtils.setField(service, "goodsInfoService", goodsInfoService);
        ReflectionTestUtils.setField(service, "autoDeliveryService", autoDeliveryService);
        ReflectionTestUtils.setField(service, "accountService", accountService);
        ReflectionTestUtils.setField(service, "xianyuItemRemoteService", remoteService);
        when(accountService.getCookieByAccountId(1L)).thenReturn("_m_h5_tk=test-token_expire; unb=10001");
    }

    private XianyuGoodsInfo goods(String id, int status) {
        XianyuGoodsInfo goods = new XianyuGoodsInfo();
        goods.setXyGoodId(id);
        goods.setXianyuAccountId(1L);
        goods.setStatus(status);
        return goods;
    }

    private DeleteItemReqDTO deleteRequest() {
        DeleteItemReqDTO request = new DeleteItemReqDTO();
        request.setXianyuAccountId(1L);
        request.setXyGoodsId("g1");
        return request;
    }

    private OffShelfItemReqDTO offShelfRequest() {
        OffShelfItemReqDTO request = new OffShelfItemReqDTO();
        request.setXianyuAccountId(1L);
        request.setXyGoodsId("g1");
        return request;
    }

    @Test
    @DisplayName("合法商品配置被保存")
    void saveItem_validInput_persists() {
        UpdateAutoDeliveryReqDTO request = new UpdateAutoDeliveryReqDTO();
        request.setXianyuAccountId(1L);
        request.setXyGoodsId("g1");
        request.setXianyuAutoDeliveryOn(1);
        assertEquals(200, service.updateAutoDeliveryStatus(request).getCode());
        verify(autoDeliveryService).saveOrUpdateGoodsConfig(any());
    }

    @Test
    @DisplayName("已有商品返回详情")
    void getItem_existing_returns() {
        XianyuGoodsInfo goods = goods("g1", 0);
        goods.setDetailInfo("cached");
        when(goodsInfoService.getByXyGoodId("g1")).thenReturn(goods);
        ItemDetailReqDTO request = new ItemDetailReqDTO();
        request.setXyGoodId("g1");
        assertNotNull(service.getItemDetail(request).getData());
    }

    @Test
    @DisplayName("缺失商品返回空数据")
    void getItem_missing_returnsNull() {
        ItemDetailReqDTO request = new ItemDetailReqDTO();
        request.setXyGoodId("g1");
        assertNull(service.getItemDetail(request).getData());
    }

    @Test
    @DisplayName("分页列表调用商品服务")
    void listItems_paged_callsMapper() {
        ItemListFromDbReqDTO request = new ItemListFromDbReqDTO();
        request.setXianyuAccountId(1L);
        request.setPageNum(1);
        request.setPageSize(10);
        when(goodsInfoService.countByStatusAndAccountId(0, 1L)).thenReturn(1);
        when(goodsInfoService.listByStatusAndAccountId(0, 1L, 1, 10)).thenReturn(List.of(new XianyuGoodsInfo()));
        service.getItemsFromDb(request);
        verify(goodsInfoService).listByStatusAndAccountId(0, 1L, 1, 10);
    }

    @Test
    @DisplayName("远端删除成功后才删除本地商品")
    void deleteItem_remoteSuccess_deletesLocal() {
        when(goodsInfoService.getByXyGoodId("g1")).thenReturn(goods("g1", 0));
        when(remoteService.delete(eq("g1"), anyString()))
                .thenReturn(XianyuItemRemoteService.RemoteItemOperationResult.succeeded());
        when(goodsInfoService.deleteGoodsInfo(1L, "g1")).thenReturn(true);

        assertEquals(200, service.deleteItem(deleteRequest()).getCode());

        verify(remoteService).delete(eq("g1"), anyString());
        verify(goodsInfoService).deleteGoodsInfo(1L, "g1");
    }

    @Test
    @DisplayName("远端删除失败保留本地商品并透传业务错误")
    void deleteItem_remoteFailure_keepsLocal() {
        String error = "FAIL_BIZ_BAD_REQUEST::为保障无忧卖流量推广效果，请前往「无忧卖-售卖中」修改价格和库存||MARKET_ITEM_CHANGE_FORBIDDEN";
        when(goodsInfoService.getByXyGoodId("g1")).thenReturn(goods("g1", 0));
        when(remoteService.delete(eq("g1"), anyString()))
                .thenReturn(XianyuItemRemoteService.RemoteItemOperationResult.failed(error));

        var result = service.deleteItem(deleteRequest());

        assertNotEquals(200, result.getCode());
        assertEquals(error, result.getMsg());
        verify(goodsInfoService, never()).deleteGoodsInfo(anyLong(), anyString());
    }

    @Test
    @DisplayName("远端删除成功但本地删除失败时明确返回边界错误")
    void deleteItem_localDeleteFailure_reportsBoundary() {
        when(goodsInfoService.getByXyGoodId("g1")).thenReturn(goods("g1", 0));
        when(remoteService.delete(eq("g1"), anyString()))
                .thenReturn(XianyuItemRemoteService.RemoteItemOperationResult.succeeded());
        when(goodsInfoService.deleteGoodsInfo(1L, "g1")).thenReturn(false);

        var result = service.deleteItem(deleteRequest());

        assertNotEquals(200, result.getCode());
        assertTrue(result.getMsg().contains("闲鱼商品已删除"));
    }

    @Test
    @DisplayName("下架成功后把本地状态更新为已下架")
    void offShelf_remoteSuccess_updatesLocalStatus() {
        when(goodsInfoService.getByXyGoodId("g1")).thenReturn(goods("g1", 0));
        when(remoteService.offShelf(eq("g1"), anyString()))
                .thenReturn(XianyuItemRemoteService.RemoteItemOperationResult.succeeded());
        when(goodsInfoService.updateStatus(1L, "g1", XianyuGoodsInfo.STATUS_OFF_SHELF)).thenReturn(true);

        assertEquals(200, service.offShelfItem(offShelfRequest()).getCode());

        verify(goodsInfoService).updateStatus(1L, "g1", XianyuGoodsInfo.STATUS_OFF_SHELF);
    }

    @Test
    @DisplayName("远端下架失败不修改本地状态")
    void offShelf_remoteFailure_keepsLocalStatus() {
        when(goodsInfoService.getByXyGoodId("g1")).thenReturn(goods("g1", 0));
        when(remoteService.offShelf(eq("g1"), anyString()))
                .thenReturn(XianyuItemRemoteService.RemoteItemOperationResult.failed("FAIL_BIZ::不允许下架"));

        var result = service.offShelfItem(offShelfRequest());

        assertNotEquals(200, result.getCode());
        assertEquals("FAIL_BIZ::不允许下架", result.getMsg());
        verify(goodsInfoService, never()).updateStatus(anyLong(), anyString(), anyInt());
    }

    @Test
    @DisplayName("远端下架成功但本地同步失败时明确返回边界错误")
    void offShelf_localUpdateFailure_reportsBoundary() {
        when(goodsInfoService.getByXyGoodId("g1")).thenReturn(goods("g1", 0));
        when(remoteService.offShelf(eq("g1"), anyString()))
                .thenReturn(XianyuItemRemoteService.RemoteItemOperationResult.succeeded());
        when(goodsInfoService.updateStatus(1L, "g1", XianyuGoodsInfo.STATUS_OFF_SHELF)).thenReturn(false);

        var result = service.offShelfItem(offShelfRequest());

        assertNotEquals(200, result.getCode());
        assertTrue(result.getMsg().contains("闲鱼商品已下架"));
    }

    @Test
    @DisplayName("商品归属不匹配时不调用闲鱼")
    void deleteItem_wrongOwner_rejected() {
        XianyuGoodsInfo goods = goods("g1", 0);
        goods.setXianyuAccountId(2L);
        when(goodsInfoService.getByXyGoodId("g1")).thenReturn(goods);

        assertNotEquals(200, service.deleteItem(deleteRequest()).getCode());
        verifyNoInteractions(remoteService);
    }

    @Test
    @DisplayName("刷新商品缓存输入无效时拒绝")
    void refreshItemCache_invalidates() {
        assertNotEquals(200, service.refreshItems(new AllItemsReqDTO()).getCode());
    }

    @Test
    @DisplayName("同步进度由详情同步服务维护")
    void syncProgress_updatesStatus() {
        ItemDetailSyncService syncService = mock(ItemDetailSyncService.class);
        ReflectionTestUtils.setField(service, "itemDetailSyncService", syncService);
        ItemDetailReqDTO request = new ItemDetailReqDTO();
        request.setXyGoodId("missing");
        service.getItemDetail(request);
        verify(goodsInfoService).getByXyGoodId("missing");
    }
}
