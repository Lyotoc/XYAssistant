package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.cache.LocalMapCacheServiceImpl;
import com.feijimiao.xianyuassistant.controller.dto.OpportunityFeedReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.OpportunityFeedRespDTO;
import com.feijimiao.xianyuassistant.entity.XianyuCookie;
import com.feijimiao.xianyuassistant.mapper.XianyuCookieMapper;
import com.feijimiao.xianyuassistant.service.AccountService;
import com.feijimiao.xianyuassistant.service.NotificationService;
import com.feijimiao.xianyuassistant.service.XianyuMtopClient;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OpportunityDiscoveryServiceTest {

    private static final String MINIMAL_FEED_RESPONSE = """
            {
              "ret":["SUCCESS::调用成功"],
              "data":{"cardList":[{"cardData":{
                "itemId":"1",
                "detailParams":{"title":"缓存测试","itemId":"1"},
                "priceInfo":{"price":"10"}
              }}]}
            }
            """;

    @Test
    void reusesAccountScopedFeedCache() {
        XianyuCookieMapper cookieMapper = mock(XianyuCookieMapper.class);
        XianyuMtopClient client = mock(XianyuMtopClient.class);
        XianyuCookie cookie = new XianyuCookie();
        cookie.setXianyuAccountId(7L);
        cookie.setCookieText("_m_h5_tk=test");
        when(cookieMapper.selectOne(any())).thenReturn(cookie);
        when(client.call(
                eq("mtop.taobao.idlehome.home.webpc.feed"),
                eq("1.0"),
                anyMap(),
                eq("_m_h5_tk=test"),
                eq("a21ybx.home.0.0"),
                isNull()))
                .thenReturn(MINIMAL_FEED_RESPONSE);

        OpportunityDiscoveryService service = new OpportunityDiscoveryService(
                cookieMapper,
                client,
                new LocalMapCacheServiceImpl(),
                mock(AccountService.class),
                mock(NotificationService.class));
        OpportunityFeedReqDTO request = new OpportunityFeedReqDTO();
        request.setAccountId(7L);

        var first = service.getFeed(request).getData();
        var second = service.getFeed(request).getData();

        assertFalse(first.isStale());
        assertTrue(second.isCached());
        verify(client).call(
                eq("mtop.taobao.idlehome.home.webpc.feed"),
                eq("1.0"),
                anyMap(),
                eq("_m_h5_tk=test"),
                eq("a21ybx.home.0.0"),
                isNull());
    }

    @Test
    void parsesFeedWithoutInventingMissingMetrics() throws Exception {
        String response = """
                {
                  "ret":["SUCCESS::调用成功"],
                  "data":{
                    "nextPage":true,
                    "cardList":[{
                      "cardData":{
                        "itemId":"756031262988",
                        "categoryId":50025461,
                        "city":"杭州",
                        "detailParams":{
                          "itemId":"756031262988",
                          "title":"测试商品",
                          "picUrl":"//img.example.com/cover.jpg",
                          "userNick":"卖***家"
                        },
                        "user":{"userId":"2200123456789","userNick":"卖***家"},
                        "priceInfo":{"price":"86","oriPrice":"399"},
                        "fishTags":{"r3":{"tagList":[{"data":{"content":"19人想要"}}]}}
                      }
                    }]
                  }
                }
                """;

        OpportunityFeedRespDTO result =
                OpportunityDiscoveryService.parseFeedResponse(response, "", 9L);

        assertTrue(result.isHasNextPage());
        assertFalse(result.isCached());
        assertEquals(9L, result.getAccountIdUsed());
        assertEquals(1, result.getList().size());
        var item = result.getList().get(0);
        assertEquals("756031262988", item.getItemId());
        assertEquals("测试商品", item.getTitle());
        assertEquals(86.0, item.getPrice());
        assertEquals(399.0, item.getOriginalPrice());
        assertEquals("https://img.example.com/cover.jpg", item.getImageUrl());
        assertEquals(19, item.getWantCount());
        assertEquals("杭州", item.getCity());
        assertEquals("2200123456789", item.getSellerId());
        assertEquals("卖***家", item.getSellerNick());
    }

    @Test
    void keepsAbsentFeedFieldsNull() throws Exception {
        String response = """
                {
                  "ret":["SUCCESS::调用成功"],
                  "data":{"cardList":[{"cardData":{
                    "itemId":"1",
                    "detailParams":{"title":"字段不完整商品","itemId":"1"},
                    "priceInfo":{"price":"0","oriPrice":"0"}
                  }}]}
                }
                """;

        var item = OpportunityDiscoveryService
                .parseFeedResponse(response, "", 1L).getList().get(0);

        assertNull(item.getPrice());
        assertNull(item.getOriginalPrice());
        assertNull(item.getWantCount());
        assertNull(item.getCity());
        assertNull(item.getSellerId());
        assertNull(item.getSellerNick());
    }

    @Test
    void parsesDynamicChannelsFromHomeConfiguration() throws Exception {
        String response = """
                {
                  "ret":["SUCCESS::调用成功"],
                  "data":{"pageConfInfo":{"sections":[
                    {"machId":"163816","mainTitle":"手机数码","subTitle":"热门装备省心入"},
                    {"machId":"163873","mainTitle":"衣橱捡漏","subTitle":"时尚美衣低价淘"}
                  ]}}
                }
                """;

        var channels = OpportunityDiscoveryService.parseChannelResponse(response);

        assertEquals(2, channels.size());
        assertEquals("163816_1", channels.get(0).getId());
        assertEquals("手机数码", channels.get(0).getLabel());
    }

    @Test
    void mergesAndDeduplicatesSearchSuggestions() throws Exception {
        String shade = """
                {
                  "ret":["SUCCESS::调用成功"],
                  "data":{"singleShadeWords":[
                    {"showText":"电影票"},
                    {"showText":"手机二手"}
                  ]}
                }
                """;
        String activate = """
                {
                  "ret":["SUCCESS::调用成功"],
                  "data":{"cardList":[{"cardData":{"hotwords":[
                    {"content":"电影票","link":"https://example.com/activity"},
                    {"content":"暑假出游","link":"https://example.com/travel"}
                  ]}}]}
                }
                """;

        var result = OpportunityDiscoveryService
                .parseSuggestionResponses(shade, activate, 2L);

        assertEquals(3, result.getSuggestions().size());
        assertEquals("电影票", result.getSuggestions().get(0).getKeyword());
        assertEquals("暑假出游", result.getSuggestions().get(2).getKeyword());
        assertEquals("activity", result.getSuggestions().get(2).getType());
    }
}
