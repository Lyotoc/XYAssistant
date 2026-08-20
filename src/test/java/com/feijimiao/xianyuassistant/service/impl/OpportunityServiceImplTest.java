package com.feijimiao.xianyuassistant.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class OpportunityServiceImplTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void extractsAndDeduplicatesDetailImages() throws Exception {
        var root = objectMapper.readTree("""
                {
                  "data": {
                    "itemDO": {
                      "imageInfos": [
                        {"url":"//img.example.com/cover.jpg"},
                        {"url":"https://img.example.com/detail.jpg"},
                        {"picUrl":"//img.example.com/cover.jpg"}
                      ]
                    }
                  }
                }
                """);

        assertEquals(List.of(
                "https://img.example.com/cover.jpg",
                "https://img.example.com/detail.jpg"
        ), OpportunityServiceImpl.extractDetailImageUrls(root));
    }

    @Test
    void extractsSellerIdFromItemDetail() throws Exception {
        var root = objectMapper.readTree("""
                {
                  "data": {
                    "trackParams": {"itemId":"1062531151065"},
                    "itemDO": {
                      "browseCnt":3,
                      "soldCnt":1,
                      "imageInfos": [{"url":"//img.example.com/cover.jpg"}]
                    },
                    "sellerDO": {
                      "sellerId":"2200123456789",
                      "nick":"测试卖家",
                      "hasSoldNumInteger":149,
                      "itemCount":106
                    }
                  }
                }
                """);

        var detail = OpportunityServiceImpl.extractOpportunityItemDetail(
                root, "fallback-item");

        assertEquals("1062531151065", detail.getItemId());
        assertEquals("2200123456789", detail.getSellerId());
        assertEquals("测试卖家", detail.getSellerNick());
        assertEquals(3, detail.getViewCount());
        assertEquals(1, detail.getSoldCount());
        assertEquals(149, detail.getSellerSoldCount());
        assertEquals(106, detail.getSellerItemCount());
        assertEquals(List.of("https://img.example.com/cover.jpg"), detail.getImageUrls());
    }

    @Test
    void buildsSearchAndDetailDataExactlyLikeCapturedHar() {
        Map<String, Object> search = OpportunityServiceImpl.buildSearchRequestData(
                "飞机", 1, 30);

        assertEquals(List.of(
                "pageNumber", "keyword", "fromFilter", "rowsPerPage",
                "sortValue", "sortField", "customDistance", "gps",
                "propValueStr", "customGps", "searchReqFromPage",
                "extraFilterValue", "userPositionJson"
        ), List.copyOf(search.keySet()));
        assertEquals(false, search.get("fromFilter"));
        assertEquals(30, search.get("rowsPerPage"));
        assertEquals(Map.of(), search.get("propValueStr"));
        assertEquals("pcSearch", search.get("searchReqFromPage"));
        assertEquals("{}", search.get("extraFilterValue"));
        assertEquals("{}", search.get("userPositionJson"));
        assertEquals(
                Map.of("itemId", "1069109658090"),
                OpportunityServiceImpl.buildDetailRequestData("1069109658090"));
    }

    @Test
    void doesNotTreatSearchSellerTokenAsNumericSellerId() {
        assertNull(OpportunityServiceImpl.numericIdOrNull(
                "q502aFRrOUdLcVsJeOKw2Q=="));
        assertEquals("1751900097",
                OpportunityServiceImpl.numericIdOrNull("1751900097"));
    }

    @Test
    void calculatesInterpolatedPercentiles() {
        List<Double> values = List.of(10.0, 20.0, 30.0, 40.0);

        assertEquals(17.5, OpportunityServiceImpl.percentile(values, 0.25));
        assertEquals(25.0, OpportunityServiceImpl.percentile(values, 0.50));
        assertEquals(75.0, OpportunityServiceImpl.rankPercentile(values, 30.0));
    }

    @Test
    void normalizesShopPageSizeWithinXianyuLimit() {
        assertEquals(OpportunityServiceImpl.SHOP_PAGE_SIZE_DEFAULT,
                OpportunityServiceImpl.normalizeShopPageSize(null));
        assertEquals(OpportunityServiceImpl.SHOP_PAGE_SIZE_DEFAULT,
                OpportunityServiceImpl.normalizeShopPageSize(0));
        assertEquals(10, OpportunityServiceImpl.normalizeShopPageSize(10));
        assertEquals(OpportunityServiceImpl.SHOP_PAGE_SIZE_MAX,
                OpportunityServiceImpl.normalizeShopPageSize(30));
        assertEquals(OpportunityServiceImpl.SHOP_PAGE_SIZE_MAX,
                OpportunityServiceImpl.normalizeShopPageSize(100));
    }

    @Test
    void detectsShopPageLimitRetMessages() {
        assertEquals(true, OpportunityServiceImpl.isShopPageLimitRet(
                "FAIL_BIZ_FORBIDDEN::||最大可查看页数或者每页最大可查看商品数超限"));
        assertEquals(true, OpportunityServiceImpl.isShopPageLimitRet(
                "闲鱼店铺商品获取失败：FAIL_BIZ_FORBIDDEN::||最大可查看页数或者每页最大可查看商品数超限"));
        assertEquals(false, OpportunityServiceImpl.isShopPageLimitRet(
                "FAIL_SYS_SESSION_EXPIRED::Session过期"));
        assertEquals(false, OpportunityServiceImpl.isShopPageLimitRet(null));
    }
}
