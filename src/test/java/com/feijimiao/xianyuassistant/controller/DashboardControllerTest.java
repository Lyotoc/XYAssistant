package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.mapper.XianyuAccountMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsInfoMapper;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DashboardControllerTest {
    private DashboardController controller; private XianyuAccountMapper accountMapper; private XianyuGoodsInfoMapper goodsMapper;
    @BeforeEach void setUp() { controller = new DashboardController(); accountMapper = mock(XianyuAccountMapper.class); goodsMapper = mock(XianyuGoodsInfoMapper.class); ReflectionTestUtils.setField(controller,"accountMapper",accountMapper); ReflectionTestUtils.setField(controller,"goodsMapper",goodsMapper); }
    @Test @DisplayName("仪表板统计返回账号与商品数量") void getDashboardStats_returnsCounts() {
        when(accountMapper.selectCount(null)).thenReturn(2L); when(goodsMapper.selectCount(any())).thenReturn(5L, 3L, 1L, 1L);
        var data = controller.getDashboardStats().getData(); assertEquals(2, data.getAccountCount()); assertEquals(5, data.getItemCount()); assertEquals(3, data.getSellingItemCount());
    }
    @Test @DisplayName("统计查询异常时返回失败结果") void getDashboardStats_mapperFailure_returnsFailure() {
        when(accountMapper.selectCount(null)).thenThrow(new IllegalStateException("db unavailable"));
        var result = controller.getDashboardStats(); assertNull(result.getData()); assertNotEquals(200, result.getCode());
    }
}
