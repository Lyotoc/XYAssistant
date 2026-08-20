package com.feijimiao.xianyuassistant.controller;
import com.feijimiao.xianyuassistant.common.ResultObject; import com.feijimiao.xianyuassistant.controller.dto.*; import com.feijimiao.xianyuassistant.service.*; import org.junit.jupiter.api.*; import org.springframework.test.util.ReflectionTestUtils; import static org.junit.jupiter.api.Assertions.*; import static org.mockito.Mockito.*;
@DisplayName("商品控制器单元测试") class ItemControllerTest { ItemController c; ItemService s; @BeforeEach void setup(){c=new ItemController();s=mock(ItemService.class);ReflectionTestUtils.setField(c,"itemService",s);}
 @Test @DisplayName("合法查询返回商品列表") void listItems_valid_returnsList(){var r=new ItemListFromDbReqDTO();var e=ResultObject.success(new ItemListFromDbRespDTO());when(s.getItemsFromDb(r)).thenReturn(e);assertSame(e,c.getItemsFromDb(r));}
 @Test @DisplayName("已有商品返回详情") void getItem_existing_returnsItem(){var r=new ItemDetailReqDTO();when(s.getItemDetail(r)).thenReturn(ResultObject.success(new ItemDetailRespDTO()));assertNotNull(c.getItemDetail(r).getData());}
 @Test @DisplayName("删除商品调用服务") void deleteItem_callsService(){var r=new DeleteItemReqDTO();when(s.deleteItem(r)).thenReturn(ResultObject.success(new DeleteItemRespDTO()));c.deleteItem(r);verify(s).deleteItem(r);}
 @Test @DisplayName("下架商品调用服务") void offShelfItem_callsService(){var r=new OffShelfItemReqDTO();when(s.offShelfItem(r)).thenReturn(ResultObject.success(new OffShelfItemRespDTO()));c.offShelfItem(r);verify(s).offShelfItem(r);}
}
