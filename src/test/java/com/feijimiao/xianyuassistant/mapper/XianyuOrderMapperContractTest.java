package com.feijimiao.xianyuassistant.mapper;

import com.feijimiao.xianyuassistant.entity.XianyuOrder;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertTrue;

class XianyuOrderMapperContractTest {

    @Test
    void orderMessageUpsertUsesAccountAndOrderUniqueKey() throws Exception {
        Method method = XianyuOrderMapper.class.getMethod("upsertFromMessage", XianyuOrder.class);
        String sql = String.join(" ", method.getAnnotation(Insert.class).value());

        assertTrue(sql.contains("ON CONFLICT(xianyu_account_id, order_id)"));
        assertTrue(sql.contains("order_status=COALESCE(excluded.order_status, order_status)"));
        assertTrue(sql.contains("complete_msg=COALESCE(excluded.complete_msg, complete_msg)"));
    }

    @Test
    void buyerOrderPagingScopesAccountAndNormalizesPeerId() throws Exception {
        Method method = XianyuOrderMapper.class.getMethod(
                "selectBuyerOrders", Long.class, String.class, int.class, int.class);
        String sql = String.join(" ", method.getAnnotation(Select.class).value());

        assertTrue(sql.contains("xianyu_account_id = #{accountId}"));
        assertTrue(sql.contains("REPLACE(buyer_user_id, '@goofish', '') = #{buyerUserId}"));
        assertTrue(sql.contains("LIMIT #{limit} OFFSET #{offset}"));
    }
}
