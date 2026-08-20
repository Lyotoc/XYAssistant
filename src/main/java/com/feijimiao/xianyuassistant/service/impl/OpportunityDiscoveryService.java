package com.feijimiao.xianyuassistant.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.feijimiao.xianyuassistant.cache.CacheService;
import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.OpportunityChannelRespDTO;
import com.feijimiao.xianyuassistant.controller.dto.OpportunityDiscoveryItemDTO;
import com.feijimiao.xianyuassistant.controller.dto.OpportunityFeedReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.OpportunityFeedRespDTO;
import com.feijimiao.xianyuassistant.controller.dto.OpportunitySuggestionReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.OpportunitySuggestionRespDTO;
import com.feijimiao.xianyuassistant.entity.XianyuCookie;
import com.feijimiao.xianyuassistant.mapper.XianyuCookieMapper;
import com.feijimiao.xianyuassistant.service.AccountService;
import com.feijimiao.xianyuassistant.service.NotificationService;
import com.feijimiao.xianyuassistant.service.XianyuMtopClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 首页推荐与搜索灵感。该服务只提供发现线索，不将个性化推荐解释为市场趋势。
 */
@Slf4j
@Service
public class OpportunityDiscoveryService {

    private static final String HOME_CONFIG_URL =
            "https://h5.m.goofish.com/wow/moyu/moyu-project/xy-site/pages/home";
    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Pattern WANT_COUNT_PATTERN = Pattern.compile("(\\d+)\\+?人想要");
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final XianyuCookieMapper cookieMapper;
    private final XianyuMtopClient mtopClient;
    private final CacheService cacheService;
    private final AccountService accountService;
    private final NotificationService notificationService;
    private final ConcurrentHashMap<String, Object> cacheLocks = new ConcurrentHashMap<>();

    public OpportunityDiscoveryService(XianyuCookieMapper cookieMapper,
                                       XianyuMtopClient mtopClient,
                                       CacheService cacheService,
                                       AccountService accountService,
                                       NotificationService notificationService) {
        this.cookieMapper = cookieMapper;
        this.mtopClient = mtopClient;
        this.cacheService = cacheService;
        this.accountService = accountService;
        this.notificationService = notificationService;
    }

    public ResultObject<OpportunityFeedRespDTO> getFeed(OpportunityFeedReqDTO request) {
        XianyuCookie cookie = getCookie(request.getAccountId());
        if (cookie == null) {
            return ResultObject.failed("没有可用的闲鱼登录态，请先更新账号 Cookie");
        }
        String channel = normalizeChannel(request.getChannelId());
        String cacheKey = "opportunity:feed:" + cookie.getXianyuAccountId() + ":" + channel;
        String staleKey = cacheKey + ":stale";

        if (!request.isRefresh()) {
            OpportunityFeedRespDTO cached = cacheService.get(cacheKey, OpportunityFeedRespDTO.class);
            if (cached != null) {
                cached.setCached(true);
                return ResultObject.success(cached);
            }
        }

        Object lock = cacheLocks.computeIfAbsent(cacheKey, ignored -> new Object());
        synchronized (lock) {
            if (!request.isRefresh()) {
                OpportunityFeedRespDTO cached = cacheService.get(cacheKey, OpportunityFeedRespDTO.class);
                if (cached != null) {
                    cached.setCached(true);
                    return ResultObject.success(cached);
                }
            }
            try {
                Map<String, Object> data = new LinkedHashMap<>();
                data.put("itemId", "");
                data.put("pageSize", channel.isEmpty() ? 30 : 5);
                data.put("pageNumber", 1);
                data.put("machId", channel);
                String response = mtopClient.call(
                        "mtop.taobao.idlehome.home.webpc.feed",
                        "1.0",
                        data,
                        cookie.getCookieText(),
                        "a21ybx.home.0.0",
                        null);
                OpportunityFeedRespDTO parsed = parseFeedResponse(
                        response, channel, cookie.getXianyuAccountId());
                cacheService.put(cacheKey, parsed, 10, TimeUnit.MINUTES);
                cacheService.put(staleKey, parsed, 24, TimeUnit.HOURS);
                return ResultObject.success(parsed);
            } catch (Exception e) {
                log.warn("获取商机推荐流失败: accountId={}, channel={}",
                        cookie.getXianyuAccountId(), channel, e);
                handleRemoteFailure(cookie, e);
                OpportunityFeedRespDTO stale =
                        cacheService.get(staleKey, OpportunityFeedRespDTO.class);
                if (stale != null) {
                    stale.setCached(true);
                    stale.setStale(true);
                    return ResultObject.success(stale, "实时推荐暂不可用，已展示上次结果");
                }
                return ResultObject.failed("闲鱼推荐暂不可用，请稍后重试或使用关键词调研");
            } finally {
                cacheLocks.remove(cacheKey, lock);
            }
        }
    }

    public ResultObject<List<OpportunityChannelRespDTO>> getChannels(Long accountId,
                                                                     boolean refresh) {
        XianyuCookie cookie = getCookie(accountId);
        if (cookie == null) {
            return ResultObject.failed("没有可用的闲鱼登录态，请先更新账号 Cookie");
        }
        String cacheKey = "opportunity:channels:" + cookie.getXianyuAccountId();
        if (!refresh) {
            @SuppressWarnings("unchecked")
            List<OpportunityChannelRespDTO> cached =
                    (List<OpportunityChannelRespDTO>) cacheService.get(cacheKey);
            if (cached != null) return ResultObject.success(cached);
        }
        try {
            String response = mtopClient.call(
                    "mtop.gaia.nodejs.gaia.idle.data.gw.v2.index.get",
                    "1.0",
                    Map.of("piUrl", HOME_CONFIG_URL),
                    cookie.getCookieText(),
                    "a21ybx.home.0.0",
                    null);
            List<OpportunityChannelRespDTO> channels = parseChannelResponse(response);
            cacheService.put(cacheKey, channels, 24, TimeUnit.HOURS);
            return ResultObject.success(channels);
        } catch (Exception e) {
            log.warn("获取商机频道失败: accountId={}", cookie.getXianyuAccountId(), e);
            handleRemoteFailure(cookie, e);
            return ResultObject.success(List.of());
        }
    }

    public ResultObject<OpportunitySuggestionRespDTO> getSuggestions(
            OpportunitySuggestionReqDTO request) {
        XianyuCookie cookie = getCookie(request.getAccountId());
        if (cookie == null) {
            return ResultObject.failed("没有可用的闲鱼登录态，请先更新账号 Cookie");
        }
        String cacheKey = "opportunity:suggestions:" + cookie.getXianyuAccountId();
        if (!request.isRefresh()) {
            OpportunitySuggestionRespDTO cached =
                    cacheService.get(cacheKey, OpportunitySuggestionRespDTO.class);
            if (cached != null) {
                cached.setCached(true);
                return ResultObject.success(cached);
            }
        }
        try {
            String shadeResponse = mtopClient.call(
                    "mtop.taobao.idlemtopsearch.pc.search.shade",
                    "1.0",
                    Map.of("searchReqFromPage", "xyPchome"),
                    cookie.getCookieText(),
                    "a21ybx.home.0.0",
                    null);
            String activateResponse = mtopClient.call(
                    "mtop.taobao.idlemtopsearch.pc.item.search.activate",
                    "1.0",
                    Map.of("type", 0, "bizFrom", "pcHome",
                            "searchReqFromPage", "xyPcHome"),
                    cookie.getCookieText(),
                    "a21ybx.home.0.0",
                    null);
            OpportunitySuggestionRespDTO result = parseSuggestionResponses(
                    shadeResponse, activateResponse, cookie.getXianyuAccountId());
            cacheService.put(cacheKey, result, 30, TimeUnit.MINUTES);
            return ResultObject.success(result);
        } catch (Exception e) {
            log.warn("获取搜索灵感失败: accountId={}", cookie.getXianyuAccountId(), e);
            handleRemoteFailure(cookie, e);
            return ResultObject.failed("搜索灵感暂不可用，请稍后重试");
        }
    }

    private void handleRemoteFailure(XianyuCookie cookie, Exception exception) {
        String message = exception.getMessage() == null ? "" : exception.getMessage();
        String contextKey = "accountId:" + cookie.getXianyuAccountId();
        try {
            if (message.contains("SESSION_EXPIRED") || message.contains("请登录")) {
                accountService.updateCookieStatus(cookie.getXianyuAccountId(), 2);
                notificationService.emitEvent(
                        "cookie_expire",
                        "Cookie过期",
                        "账号 Cookie 已过期，无法获取商机推荐，请更新 Cookie",
                        contextKey);
            } else if (message.contains("RGV587") || message.contains("baxia")
                    || message.contains("被挤爆啦")) {
                notificationService.emitEvent(
                        "captcha",
                        "触发风控验证",
                        "闲鱼拦截了商机推荐请求，请稍后重试",
                        contextKey);
            }
        } catch (Exception notifyError) {
            log.warn("上报商机发现远端错误失败: accountId={}",
                    cookie.getXianyuAccountId(), notifyError);
        }
    }

    private XianyuCookie getCookie(Long accountId) {
        LambdaQueryWrapper<XianyuCookie> query = new LambdaQueryWrapper<>();
        query.eq(XianyuCookie::getCookieStatus, 1);
        if (accountId != null) {
            query.eq(XianyuCookie::getXianyuAccountId, accountId);
        }
        query.orderByDesc(XianyuCookie::getUpdatedTime).last("LIMIT 1");
        XianyuCookie cookie = cookieMapper.selectOne(query);
        if (cookie == null || cookie.getCookieText() == null
                || cookie.getCookieText().isBlank()) {
            return null;
        }
        return cookie;
    }

    static OpportunityFeedRespDTO parseFeedResponse(String response, String channel,
                                                    Long accountId) throws Exception {
        JsonNode root = readSuccessfulResponse(response);
        JsonNode data = root.path("data");
        JsonNode cards = data.path("cardList");
        OpportunityFeedRespDTO result = new OpportunityFeedRespDTO();
        result.setChannelId(channel);
        result.setHasNextPage(data.path("nextPage").asBoolean(false));
        result.setFetchedAt(now());
        result.setAccountIdUsed(accountId);
        if (!cards.isArray()) return result;

        Set<String> seen = new LinkedHashSet<>();
        for (JsonNode card : cards) {
            JsonNode cardData = card.path("cardData");
            String itemId = firstText(cardData.path("itemId"),
                    cardData.path("detailParams").path("itemId"));
            if (itemId.isBlank() || !seen.add(itemId)) continue;
            OpportunityDiscoveryItemDTO item = new OpportunityDiscoveryItemDTO();
            item.setItemId(itemId);
            item.setTitle(firstText(cardData.path("detailParams").path("title"),
                    cardData.path("titleSummary")));
            item.setPrice(parsePositiveDouble(firstText(cardData.path("priceInfo").path("price"),
                    cardData.path("detailParams").path("soldPrice"))));
            item.setOriginalPrice(parsePositiveDouble(
                    cardData.path("priceInfo").path("oriPrice").asText("")));
            item.setImageUrl(normalizeUrl(firstText(
                    cardData.path("mainPicInfo").path("url"),
                    cardData.path("mainPicInfo").path("picUrl"),
                    cardData.path("detailParams").path("picUrl"))));
            item.setImageUrls(extractImageUrls(cardData));
            if (item.getImageUrls().isEmpty() && item.getImageUrl() != null) {
                item.getImageUrls().add(item.getImageUrl());
            }
            item.setWantCount(findWantCount(cardData.path("fishTags")));
            item.setCity(emptyToNull(cardData.path("city").asText("")));
            item.setSellerId(numericIdOrNull(firstText(
                    cardData.path("user").path("userId"),
                    cardData.path("detailParams").path("userId"),
                    cardData.path("trackParams").path("sellerId"))));
            item.setSellerNick(emptyToNull(firstText(
                    cardData.path("user").path("userNick"),
                    cardData.path("detailParams").path("userNick"))));
            item.setCategoryId(emptyToNull(cardData.path("categoryId").asText("")));
            item.setSourceType("feed");
            item.setSourceChannel(channel.isEmpty() ? "main" : channel);
            item.setSourceUrl("https://www.goofish.com/item?id=" + itemId);
            result.getList().add(item);
        }
        return result;
    }

    static List<OpportunityChannelRespDTO> parseChannelResponse(String response)
            throws Exception {
        JsonNode root = readSuccessfulResponse(response);
        LinkedHashMap<String, OpportunityChannelRespDTO> channels = new LinkedHashMap<>();
        collectChannels(root.path("data").path("pageConfInfo"), channels);
        return new ArrayList<>(channels.values());
    }

    private static void collectChannels(JsonNode node,
                                        Map<String, OpportunityChannelRespDTO> channels) {
        if (node == null || node.isMissingNode() || node.isNull()) return;
        if (node.isObject()) {
            String machId = node.path("machId").asText("");
            String label = node.path("mainTitle").asText("");
            if (!machId.isBlank() && !label.isBlank()) {
                channels.putIfAbsent(machId,
                        new OpportunityChannelRespDTO(
                                machId + "_1",
                                label,
                                emptyToNull(node.path("subTitle").asText(""))));
            }
            node.elements().forEachRemaining(child -> collectChannels(child, channels));
        } else if (node.isArray()) {
            node.elements().forEachRemaining(child -> collectChannels(child, channels));
        }
    }

    static OpportunitySuggestionRespDTO parseSuggestionResponses(
            String shadeResponse, String activateResponse, Long accountId) throws Exception {
        OpportunitySuggestionRespDTO result = new OpportunitySuggestionRespDTO();
        result.setAccountIdUsed(accountId);
        result.setFetchedAt(now());
        LinkedHashMap<String, OpportunitySuggestionRespDTO.Suggestion> values =
                new LinkedHashMap<>();

        JsonNode shadeData = readSuccessfulResponse(shadeResponse).path("data");
        JsonNode words = shadeData.path("singleShadeWords");
        if (words.isArray()) {
            for (JsonNode word : words) {
                String keyword = firstText(word.path("showText"), word.path("realShade"));
                if (!keyword.isBlank()) {
                    values.putIfAbsent(keyword,
                            new OpportunitySuggestionRespDTO.Suggestion(
                                    keyword, null, "keyword"));
                }
            }
        }

        JsonNode activateCards = readSuccessfulResponse(activateResponse)
                .path("data").path("cardList");
        if (activateCards.isArray()) {
            for (JsonNode card : activateCards) {
                JsonNode hotwords = card.path("cardData").path("hotwords");
                if (!hotwords.isArray()) continue;
                for (JsonNode hotword : hotwords) {
                    String keyword = hotword.path("content").asText("");
                    if (!keyword.isBlank()) {
                        values.putIfAbsent(keyword,
                                new OpportunitySuggestionRespDTO.Suggestion(
                                        keyword,
                                        emptyToNull(hotword.path("link").asText("")),
                                        "activity"));
                    }
                }
            }
        }
        result.setSuggestions(new ArrayList<>(values.values()));
        return result;
    }

    private static JsonNode readSuccessfulResponse(String response) throws Exception {
        if (response == null || response.isBlank()) {
            throw new IllegalStateException("闲鱼接口返回空响应");
        }
        JsonNode root = OBJECT_MAPPER.readTree(response);
        JsonNode ret = root.path("ret");
        if (ret.isArray() && !ret.isEmpty()
                && !ret.get(0).asText("").contains("SUCCESS")) {
            throw new IllegalStateException(ret.get(0).asText("闲鱼接口调用失败"));
        }
        return root;
    }

    private static List<String> extractImageUrls(JsonNode cardData) {
        LinkedHashSet<String> urls = new LinkedHashSet<>();
        collectUrls(cardData.path("images"), urls);
        collectUrls(cardData.path("mainPicInfo"), urls);
        List<String> limited = new ArrayList<>();
        for (String url : urls) {
            if (limited.size() >= 9) break;
            limited.add(url);
        }
        return limited;
    }

    private static void collectUrls(JsonNode node, Set<String> urls) {
        if (node == null || node.isMissingNode() || node.isNull()) return;
        if (node.isTextual()) {
            String url = normalizeUrl(node.asText(""));
            if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                urls.add(url);
            }
        } else if (node.isContainerNode()) {
            node.elements().forEachRemaining(child -> collectUrls(child, urls));
        }
    }

    private static Integer findWantCount(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) return null;
        if (node.isTextual()) {
            Matcher matcher = WANT_COUNT_PATTERN.matcher(node.asText(""));
            if (matcher.find()) return Integer.parseInt(matcher.group(1));
            return null;
        }
        if (node.isContainerNode()) {
            for (JsonNode child : node) {
                Integer value = findWantCount(child);
                if (value != null) return value;
            }
        }
        return null;
    }

    private static String firstText(JsonNode... nodes) {
        for (JsonNode node : nodes) {
            if (node != null && node.isValueNode()) {
                String value = node.asText("").trim();
                if (!value.isBlank()) return value;
            }
        }
        return "";
    }

    private static Double parsePositiveDouble(String value) {
        try {
            if (value == null || value.isBlank()) return null;
            double parsed = Double.parseDouble(value.replace("¥", "").trim());
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String normalizeUrl(String value) {
        String normalized = emptyToNull(value);
        if (normalized == null) return null;
        return normalized.startsWith("//") ? "https:" + normalized : normalized;
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String numericIdOrNull(String value) {
        String normalized = emptyToNull(value);
        return normalized != null && normalized.matches("\\d+") ? normalized : null;
    }

    private static String normalizeChannel(String channel) {
        return channel == null ? "" : channel.trim();
    }

    private static String now() {
        return LocalDateTime.now().format(TIME_FORMATTER);
    }
}
