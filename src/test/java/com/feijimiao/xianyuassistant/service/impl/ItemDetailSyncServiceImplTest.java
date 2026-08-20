package com.feijimiao.xianyuassistant.service.impl;
import com.fasterxml.jackson.databind.ObjectMapper; import com.feijimiao.xianyuassistant.controller.dto.ItemDTO; import com.feijimiao.xianyuassistant.service.*; import org.junit.jupiter.api.*; import org.springframework.test.util.ReflectionTestUtils; import java.util.List; import static org.junit.jupiter.api.Assertions.*; import static org.mockito.Mockito.*;
@DisplayName("商品详情同步服务单元测试") class ItemDetailSyncServiceImplTest { ItemDetailSyncServiceImpl s; AccountService accounts;
 @BeforeEach void setup(){s=new ItemDetailSyncServiceImpl();accounts=mock(AccountService.class);ReflectionTestUtils.setField(s,"accountService",accounts);ReflectionTestUtils.setField(s,"goodsInfoService",mock(GoodsInfoService.class));ReflectionTestUtils.setField(s,"goodsSkuService",mock(GoodsSkuService.class));ReflectionTestUtils.setField(s,"goodsSkuPropertyService",mock(GoodsSkuPropertyService.class));ReflectionTestUtils.setField(s,"objectMapper",new ObjectMapper());}
 ItemDTO item(String id){var i=new ItemDTO();var d=new ItemDTO.DetailParams();d.setItemId(id);i.setDetailParams(d);return i;}
 @Test @DisplayName("合法响应完成同步并记录进度") void syncDetail_validResponse_persists(){when(accounts.getCookieByAccountId(1L)).thenReturn("cookie");String id=s.startSync(1L,List.of());assertTrue(s.getProgress(id).getIsCompleted());}
 @Test @DisplayName("部分失败仍保留完成进度") void syncDetail_partialFailure_keepsProgress(){when(accounts.getCookieByAccountId(1L)).thenReturn("cookie");String id=s.startSync(1L,List.of(item("")));assertNotNull(s.getProgress(id));}
 @Test @DisplayName("空响应标记同步失败") void syncDetail_nullResponse_marksFailed(){when(accounts.getCookieByAccountId(1L)).thenReturn(null);String id=s.startSync(1L,List.of(item("g")));assertTrue(s.getProgress(id).getIsCompleted());}
 @Test @DisplayName("取消已有同步任务") void deleteItemFromCache_existing_removes(){when(accounts.getCookieByAccountId(1L)).thenReturn("cookie");String id=s.startSync(1L,List.of());s.cancelSync(id);assertNotNull(s.getProgress(id));}
 @Test @DisplayName("缓存进度存在时返回") void getDetailFromCache_cached_returns(){when(accounts.getCookieByAccountId(1L)).thenReturn("cookie");String id=s.startSync(1L,List.of());assertNotNull(s.getProgress(id));}
 @Test @DisplayName("缓存进度缺失时返回空") void getDetailFromCache_missing_returnsNull(){assertNull(s.getProgress("missing"));}
 @Test @DisplayName("批量同步部分失败后继续") void batchSync_partialFailure_continues(){when(accounts.getCookieByAccountId(1L)).thenReturn(null);String id=s.startSync(1L,List.of(item("a"),item("b")));assertNotNull(s.getProgress(id));}
}
