package com.feijimiao.xianyuassistant.mapper;

import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XianyuChatMessageMapperContractTest {

    @Test
    void pollingReadsOnlyWebSocketEventsAndUsesCompositeCursor() throws Exception {
        Method method = XianyuChatMessageMapper.class.getMethod(
                "findNewWebSocketMessages", Long.class, Long.class, Long.class);
        String sql = String.join(" ", method.getAnnotation(Select.class).value());

        assertTrue(sql.contains("message_source = 'WEBSOCKET'"));
        assertTrue(sql.contains("message_time &gt; #{lastMessageTime}"));
        assertTrue(sql.contains("id &gt; #{lastEventId}"));
    }

    @Test
    void legacyPnmConversationQueriesAreRemoved() {
        var methodNames = Arrays.stream(XianyuChatMessageMapper.class.getMethods())
                .map(Method::getName)
                .toList();

        assertFalse(methodNames.contains("findConversations"));
        assertFalse(methodNames.contains("countConversations"));
        assertFalse(methodNames.contains("findMessagesByPnmId"));
        assertFalse(methodNames.contains("countByPnmId"));
    }

    @Test
    void productMessagePagingScopesByAccountConversationAndGoods() throws Exception {
        Method method = XianyuChatMessageMapper.class.getMethod(
                "findMessagesByPage", Long.class, String.class, String.class,
                String.class, int.class, int.class);
        String sql = String.join(" ", method.getAnnotation(Select.class).value());

        assertTrue(sql.contains("xianyu_account_id = #{accountId}"));
        assertTrue(sql.contains("s_id = #{conversationId}"));
        assertTrue(sql.contains("xy_goods_id = #{xyGoodsId}"));
        assertTrue(sql.contains("LIMIT #{limit} OFFSET #{offset}"));
    }
}
