package com.feijimiao.xianyuassistant.service.impl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("闲鱼远端商品操作协议测试")
class XianyuItemRemoteServiceImplTest {

    @Test
    @DisplayName("下架使用2.0接口且要求data.success为true")
    void offShelf_harSuccess_matchesProtocol() {
        StubRemoteService service = new StubRemoteService("""
                {"api":"mtop.taobao.idle.item.downshelf","data":{"success":true},
                 "ret":["SUCCESS::调用成功"],"v":"2.0"}
                """);

        var result = service.offShelf("1068895561635", "cookie");

        assertTrue(result.success());
        assertEquals("mtop.taobao.idle.item.downshelf", service.apiName);
        assertEquals("2.0", service.apiVersion);
        assertEquals("1068895561635", service.data.get("itemId"));
    }

    @Test
    @DisplayName("删除使用1.1接口且接受HAR中的空data成功响应")
    void delete_harSuccess_matchesProtocol() {
        StubRemoteService service = new StubRemoteService("""
                {"api":"com.taobao.idle.item.delete","data":{},
                 "ret":["SUCCESS::调用成功"],"v":"1.1"}
                """);

        var result = service.delete("1069876644896", "cookie");

        assertTrue(result.success());
        assertEquals("com.taobao.idle.item.delete", service.apiName);
        assertEquals("1.1", service.apiVersion);
    }

    @Test
    @DisplayName("删除透传HAR中的托管商品业务错误")
    void delete_harBusinessFailure_passesThrough() {
        String error = "FAIL_BIZ_BAD_REQUEST::为保障无忧卖流量推广效果，请前往「无忧卖-售卖中」修改价格和库存||MARKET_ITEM_CHANGE_FORBIDDEN";
        StubRemoteService service = new StubRemoteService("""
                {"api":"com.taobao.idle.item.delete","data":{},
                 "ret":["%s"],"v":"1.1"}
                """.formatted(error));

        var result = service.delete("1067940513940", "cookie");

        assertFalse(result.success());
        assertEquals(error, result.message());
    }

    @Test
    @DisplayName("下架ret成功但data未确认时仍判失败")
    void offShelf_missingDataSuccess_fails() {
        StubRemoteService service = new StubRemoteService("""
                {"api":"mtop.taobao.idle.item.downshelf","data":{},
                 "ret":["SUCCESS::调用成功"],"v":"2.0"}
                """);

        assertFalse(service.offShelf("1", "cookie").success());
    }

    @Test
    @DisplayName("畸形JSON显式返回解析失败")
    void delete_malformedJson_failsExplicitly() {
        StubRemoteService service = new StubRemoteService("not-json");

        var result = service.delete("1", "cookie");

        assertFalse(result.success());
        assertTrue(result.message().startsWith("解析闲鱼响应失败:"));
    }

    private static class StubRemoteService extends XianyuItemRemoteServiceImpl {
        private final String response;
        private String apiName;
        private String apiVersion;
        private Map<String, Object> data;

        private StubRemoteService(String response) {
            this.response = response;
        }

        @Override
        protected String invokeApi(String apiName, String apiVersion, Map<String, Object> data, String cookie) {
            this.apiName = apiName;
            this.apiVersion = apiVersion;
            this.data = data;
            return response;
        }
    }
}
