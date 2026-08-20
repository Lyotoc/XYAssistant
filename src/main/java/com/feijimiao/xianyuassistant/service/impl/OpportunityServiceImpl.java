package com.feijimiao.xianyuassistant.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.*;
import com.feijimiao.xianyuassistant.entity.AsyncTask;
import com.feijimiao.xianyuassistant.entity.OpportunityAnalysis;
import com.feijimiao.xianyuassistant.entity.OpportunityProduct;
import com.feijimiao.xianyuassistant.entity.XianyuAccount;
import com.feijimiao.xianyuassistant.entity.XianyuCookie;
import com.feijimiao.xianyuassistant.mapper.OpportunityAnalysisMapper;
import com.feijimiao.xianyuassistant.mapper.OpportunityProductMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuAccountMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuCookieMapper;
import com.feijimiao.xianyuassistant.config.rag.DynamicAIChatClientManager;
import com.feijimiao.xianyuassistant.service.AccountService;
import com.feijimiao.xianyuassistant.service.AsyncTaskService;
import com.feijimiao.xianyuassistant.service.ItemService;
import com.feijimiao.xianyuassistant.service.NotificationService;
import com.feijimiao.xianyuassistant.service.OpportunityService;
import com.feijimiao.xianyuassistant.service.XianyuBrowserPublisher;
import com.feijimiao.xianyuassistant.utils.XianyuApiUtils;
import com.feijimiao.xianyuassistant.utils.XianyuSignUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 商机发现服务实现类
 */
@Slf4j
@Service
public class OpportunityServiceImpl implements OpportunityService {

    /** 关键词搜索默认/常用 pageSize（PC 搜索 HAR rowsPerPage=30）。 */
    static final int KEYWORD_PAGE_SIZE_DEFAULT = 30;
    /** 店铺商品列表默认 pageSize。xyh.item.list 对每页数量更严，不能直接复用搜索的 30。 */
    static final int SHOP_PAGE_SIZE_DEFAULT = 20;
    /** 店铺商品列表允许的最大 pageSize。 */
    static final int SHOP_PAGE_SIZE_MAX = 20;
    /** 店铺接口因页大小超限时的降级 pageSize。 */
    static final int SHOP_PAGE_SIZE_FALLBACK = 10;

    /**
     * 搜索结果（包含分页信息）
     */
    @Data
    private static class SearchResult {
        private List<Map<String, Object>> items = new ArrayList<>();
        private boolean hasNextPage = false;
        private int totalCount = 0;
        /** 标记搜索期间检测到Cookie已过期（闲鱼API返回SESSION_EXPIRED等） */
        private boolean cookieExpired = false;
        /** 过期Cookie所属账号ID（用于外层发通知/更新状态） */
        private Long expiredAccountId = null;
        /** 错误信息（闲鱼API返回非SUCCESS等），设置后外层返回failed触发前端toast */
        private String errorMessage = null;
        /** 错误对应的事件类型（如 captcha），设置后外层 emitEvent + failedWithEvent，使通知模块统一处理 */
        private String errorEventType = null;
        /** 本次远程请求实际使用的账号，详情补充必须复用同一登录态。 */
        private Long accountIdUsed = null;
        /** 实际生效的每页数量（店铺模式可能被规范化或降级）。 */
        private Integer pageSizeUsed = null;
    }

    @Autowired
    private OpportunityProductMapper productMapper;

    @Autowired
    private OpportunityAnalysisMapper analysisMapper;

    @Autowired
    private XianyuAccountMapper accountMapper;

    @Autowired
    private XianyuCookieMapper cookieMapper;

    @Autowired
    private DynamicAIChatClientManager dynamicAIChatClientManager;

    @Autowired
    private AccountService accountService;

    @Autowired
    private XianyuBrowserPublisher xianyuBrowserPublisher;

    @Autowired
    private ItemService itemService;

    @Autowired
    private AsyncTaskService asyncTaskService;

    @Autowired
    @Lazy
    private OpportunityService self;

    @Autowired
    private NotificationService notificationService;

    private static final DateTimeFormatter DATETIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final String OPPORTUNITY_USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) "
                    + "AppleWebKit/605.1.15 (KHTML, like Gecko) "
                    + "Version/26.5.2 Safari/605.1.15";
    private static final String SEARCH_SPM_CNT = "a21ybx.search.0.0";
    private static final String SEARCH_SPM_PRE = "a21ybx.home.searchInput.0";
    private static final String DETAIL_SPM_CNT = "a21ybx.item.0.0";
    private static final String DETAIL_SPM_PRE_PREFIX =
            "a21ybx.search.searchFeedList.3.";
    private static final String LOG_ID_ALPHABET =
            "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private String getCurrentTimeString() {
        return LocalDateTime.now().format(DATETIME_FORMATTER);
    }

    private static Map<String, String> opportunityHarHeaders() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("User-Agent", OPPORTUNITY_USER_AGENT);
        headers.put("Accept-Language", "zh-CN,zh-Hans;q=0.9");
        headers.put("Priority", "u=3, i");
        // Safari HAR 不发送 Client Hints，移除通用工具类中的 Chromium 默认头。
        headers.put("Sec-Ch-Ua", null);
        headers.put("Sec-Ch-Ua-Mobile", null);
        headers.put("Sec-Ch-Ua-Platform", null);
        return headers;
    }

    private static String newHarLogId() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        StringBuilder value = new StringBuilder(14);
        for (int i = 0; i < 14; i++) {
            value.append(LOG_ID_ALPHABET.charAt(
                    random.nextInt(LOG_ID_ALPHABET.length())));
        }
        return value.toString();
    }

    /**
     * 获取有效的Cookie
     */
    private String getValidCookie() {
        XianyuCookie cookie = getValidCookieEntry();
        return cookie != null ? cookie.getCookieText() : null;
    }

    /**
     * 获取有效的Cookie记录（含账号ID，用于Cookie过期时发通知/更新状态）
     */
    private XianyuCookie getValidCookieEntry() {
        try {
            // 查询状态为1（正常）的Cookie
            LambdaQueryWrapper<XianyuCookie> queryWrapper = new LambdaQueryWrapper<>();
            queryWrapper.eq(XianyuCookie::getCookieStatus, 1)
                       .orderByDesc(XianyuCookie::getUpdatedTime)
                       .last("LIMIT 1");
            XianyuCookie cookie = cookieMapper.selectOne(queryWrapper);

            if (cookie != null && cookie.getCookieText() != null && !cookie.getCookieText().isEmpty()) {
                log.info("获取到有效Cookie, accountId={}", cookie.getXianyuAccountId());
                return cookie;
            }

            log.warn("未找到有效的Cookie");
            return null;
        } catch (Exception e) {
            log.error("获取Cookie失败", e);
            return null;
        }
    }

    /**
     * 调用闲鱼搜索API
     */
    private SearchResult callXianyuSearchApi(String keyword, int pageNum, int pageSize) {
        return callXianyuSearchApi(keyword, pageNum, pageSize, null, null);
    }

    @Override
    public ResultObject<List<String>> getItemImages(String itemId, Long accountId) {
        ResultObject<OpportunityItemDetailRespDTO> detailResult =
                getItemDetail(itemId, accountId);
        if (detailResult.getCode() != 200 || detailResult.getData() == null) {
            return ResultObject.success(List.of());
        }
        return ResultObject.success(detailResult.getData().getImageUrls());
    }

    @Override
    public ResultObject<OpportunityItemDetailRespDTO> getItemDetail(
            String itemId, Long accountId) {
        if (itemId == null || itemId.isBlank()) {
            return ResultObject.failed("商品ID不能为空");
        }
        try {
            String cookieStr = accountId != null ? getCookieByAccountId(accountId) : getValidCookie();
            if (cookieStr == null || cookieStr.isBlank()) {
                log.warn("商机商品详情跳过补充: itemId={}, reason=未找到有效Cookie", itemId);
                return ResultObject.success(emptyOpportunityItemDetail(itemId));
            }

            Map<String, Object> dataMap = buildDetailRequestData(itemId.trim());
            String logId = newHarLogId();
            XianyuApiUtils.ApiCallResultWithHeaders apiResult =
                    XianyuApiUtils.callApiWithHeaders(
                            "mtop.taobao.idle.pc.detail",
                            dataMap,
                            cookieStr,
                            DETAIL_SPM_CNT,
                            DETAIL_SPM_PRE_PREFIX + logId,
                            opportunityHarHeaders(),
                            Map.of("log_id", logId));
            String response = apiResult.getBody();
            if (response == null || !XianyuApiUtils.isSuccess(response)) {
                String reason = response == null ? "响应为空" : XianyuApiUtils.extractError(response);
                log.warn("商机商品详情接口不可用: itemId={}, reason={}", itemId, reason);
                // sellerId/图片只是线索详情的补充字段。闲鱼详情接口可能触发
                // FAIL_SYS_USER_VALIDATE，不能因此让全局请求拦截器弹出错误并打断详情浏览。
                return ResultObject.success(emptyOpportunityItemDetail(itemId));
            }

            OpportunityItemDetailRespDTO detail =
                    extractOpportunityItemDetail(objectMapper.readTree(response), itemId.trim());
            log.info("商机商品详情获取完成: itemId={}, sellerIdPresent={}, imageCount={}",
                    itemId, detail.getSellerId() != null, detail.getImageUrls().size());
            return ResultObject.success(detail);
        } catch (Exception e) {
            log.error("获取商机商品详情失败: itemId={}", itemId, e);
            return ResultObject.success(emptyOpportunityItemDetail(itemId));
        }
    }

    private static OpportunityItemDetailRespDTO emptyOpportunityItemDetail(String itemId) {
        OpportunityItemDetailRespDTO detail = new OpportunityItemDetailRespDTO();
        detail.setItemId(itemId == null ? null : itemId.trim());
        return detail;
    }

    static OpportunityItemDetailRespDTO extractOpportunityItemDetail(
            JsonNode root, String fallbackItemId) {
        JsonNode data = root.path("data");
        JsonNode item = !data.path("itemDO").isMissingNode()
                ? data.path("itemDO") : root.path("itemDO");
        JsonNode seller = !data.path("sellerDO").isMissingNode()
                ? data.path("sellerDO") : root.path("sellerDO");

        OpportunityItemDetailRespDTO detail = new OpportunityItemDetailRespDTO();
        detail.setItemId(firstNonBlank(
                item.path("itemId").asText(""),
                data.path("trackParams").path("itemId").asText(""),
                fallbackItemId));
        detail.setSellerId(emptyToNull(firstNonBlank(
                seller.path("sellerId").asText(""),
                item.path("sellerId").asText(""),
                data.path("trackParams").path("sellerId").asText(""))));
        detail.setSellerNick(emptyToNull(firstNonBlank(
                seller.path("nick").asText(""),
                seller.path("uniqueName").asText(""),
                seller.path("displayNick").asText(""),
                item.path("userNick").asText(""))));
        detail.setViewCount(nullableInt(item.path("browseCnt")));
        detail.setSoldCount(nullableInt(item.path("soldCnt")));
        detail.setSellerSoldCount(nullableInt(seller.path("hasSoldNumInteger")));
        detail.setSellerItemCount(nullableInt(seller.path("itemCount")));
        detail.setImageUrls(extractDetailImageUrls(root));
        return detail;
    }

    private static Integer nullableInt(JsonNode node) {
        return node != null && node.isNumber() ? node.asInt() : null;
    }

    static List<String> extractDetailImageUrls(JsonNode root) {
        LinkedHashSet<String> urls = new LinkedHashSet<>();
        JsonNode data = root.path("data");
        JsonNode item = !data.path("itemDO").isMissingNode()
                ? data.path("itemDO") : root.path("itemDO");
        String[] fields = {"imageInfos", "imageList", "images", "mainPic", "picList"};
        for (String field : fields) {
            collectImageUrls(item.path(field), urls);
        }
        // 部分版本将图片字段放在 data 顶层。
        for (String field : fields) {
            collectImageUrls(data.path(field), urls);
        }
        return urls.stream().limit(9).toList();
    }

    private static void collectImageUrls(JsonNode node, Set<String> urls) {
        if (node == null || node.isMissingNode() || node.isNull()) return;
        if (node.isTextual()) {
            String text = node.asText().trim();
            if (text.startsWith("[")) {
                try {
                    collectImageUrls(objectMapper.readTree(text), urls);
                    return;
                } catch (Exception ignored) {
                }
            }
            addImageUrl(text, urls);
            return;
        }
        if (node.isArray()) {
            for (JsonNode entry : node) collectImageUrls(entry, urls);
            return;
        }
        if (node.isObject()) {
            String[] urlFields = {"url", "picUrl", "imageUrl"};
            for (String field : urlFields) {
                if (node.has(field)) addImageUrl(node.path(field).asText(""), urls);
            }
        }
    }

    private static void addImageUrl(String value, Set<String> urls) {
        if (value == null || value.isBlank()) return;
        String url = value.trim();
        if (url.startsWith("//")) url = "https:" + url;
        if (url.startsWith("http://") || url.startsWith("https://")) urls.add(url);
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value.trim();
        }
        return "";
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    static String numericIdOrNull(String value) {
        String normalized = emptyToNull(value);
        return normalized != null && normalized.matches("\\d+") ? normalized : null;
    }

    /**
     * 店铺商品列表 pageSize 规范化：null/非法回落到默认值，并钳制到闲鱼允许上限。
     */
    static int normalizeShopPageSize(Integer pageSize) {
        if (pageSize == null || pageSize < 1) {
            return SHOP_PAGE_SIZE_DEFAULT;
        }
        return Math.min(pageSize, SHOP_PAGE_SIZE_MAX);
    }

    static boolean isShopPageLimitRet(String retStr) {
        if (retStr == null || retStr.isBlank()) {
            return false;
        }
        return retStr.contains("最大可查看页数")
                || retStr.contains("每页最大可查看商品数")
                || (retStr.contains("FAIL_BIZ_FORBIDDEN") && retStr.contains("超限"));
    }

    private static boolean isShopPageLimitError(SearchResult result) {
        return result != null
                && !result.isCookieExpired()
                && isShopPageLimitRet(result.getErrorMessage());
    }

    private static String firstNumericId(String... values) {
        for (String value : values) {
            String numeric = numericIdOrNull(value);
            if (numeric != null) return numeric;
        }
        return null;
    }

    static Map<String, Object> buildDetailRequestData(String itemId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("itemId", itemId);
        return data;
    }

    static Map<String, Object> buildSearchRequestData(String keyword,
                                                       int pageNumber,
                                                       int rowsPerPage) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("pageNumber", pageNumber);
        data.put("keyword", keyword);
        data.put("fromFilter", false);
        data.put("rowsPerPage", rowsPerPage);
        data.put("sortValue", "");
        data.put("sortField", "");
        data.put("customDistance", "");
        data.put("gps", "");
        data.put("propValueStr", new LinkedHashMap<>());
        data.put("customGps", "");
        data.put("searchReqFromPage", "pcSearch");
        data.put("extraFilterValue", "{}");
        data.put("userPositionJson", "{}");
        return data;
    }

    private SearchResult callXianyuSearchApi(String keyword, int pageNum, int pageSize, String cookieStrOverride, Long accountId) {
        SearchResult searchResult = new SearchResult();
        try {
            String cookiesStr = cookieStrOverride;
            // 默认Cookie路径：从有效Cookie记录中取cookieText和accountId
            if (cookiesStr == null || cookiesStr.isEmpty()) {
                XianyuCookie cookieEntry = getValidCookieEntry();
                if (cookieEntry != null) {
                    cookiesStr = cookieEntry.getCookieText();
                    if (accountId == null) {
                        accountId = cookieEntry.getXianyuAccountId();
                    }
                }
            }
            if (cookiesStr == null || cookiesStr.isEmpty()) {
                log.error("未找到有效的Cookie，无法调用闲鱼API");
                searchResult.setErrorMessage("没有可用的有效Cookie，请先在账号管理中更新Cookie");
                return searchResult;
            }

            // 检查Cookie中是否包含必需的token
            Map<String, String> cookies = XianyuSignUtils.parseCookies(cookiesStr);
            if (!cookies.containsKey("_m_h5_tk") || cookies.get("_m_h5_tk").isEmpty()) {
                log.error("Cookie中缺少_m_h5_tk字段");
                searchResult.setErrorMessage("Cookie格式异常，缺少_m_h5_tk字段，请重新更新Cookie");
                return searchResult;
            }

            searchResult.setAccountIdUsed(accountId);

            // 严格按 PC 搜索 HAR 的字段名、类型和顺序构建请求。
            Map<String, Object> dataMap =
                    buildSearchRequestData(keyword, pageNum, pageSize);

            log.info("调用闲鱼搜索API: keyword={}, pageNumber={}, pageSize={}", keyword, pageNum, pageSize);
            
            // 解析Cookie获取token
            Map<String, String> cookieMap = XianyuSignUtils.parseCookies(cookiesStr);
            String token = XianyuSignUtils.extractToken(cookieMap);
            log.debug("搜索API签名Token是否可用: {}", token != null && !token.isBlank());
            
            // 调用API
            XianyuApiUtils.ApiCallResultWithHeaders apiResult =
                    XianyuApiUtils.callApiWithHeaders(
                            "mtop.taobao.idlemtopsearch.pc.search",
                            dataMap,
                            cookiesStr,
                            SEARCH_SPM_CNT,
                            SEARCH_SPM_PRE,
                            opportunityHarHeaders());
            String response = apiResult.getBody();

            if (response == null) {
                log.error("闲鱼搜索API返回空响应");
                searchResult.setErrorMessage("闲鱼搜索接口无响应，请稍后重试");
                return searchResult;
            }

            log.info("闲鱼搜索API响应长度: {}", response.length());

            if(log.isDebugEnabled()){
                log.debug("闲鱼搜索｜ response => {}",objectMapper.writeValueAsString(response));
            }

            // 解析响应
            JsonNode responseMap = objectMapper.readTree(response);
            
            // 检查是否成功
            JsonNode ret = responseMap.get("ret");
            if (ret != null && ret.isArray() && ret.size() > 0) {
                String retStr = ret.get(0).asText();
                if (retStr.contains("SESSION_EXPIRED") || retStr.contains("FAIL_SESSION_EXPIRED") || retStr.contains("请登录")) {
                    log.error("闲鱼搜索API返回Cookie过期: {}, accountId={}", retStr, accountId);
                    // 标记Cookie已过期，由search外层统一发通知/更新状态/返回失败提示
                    searchResult.setCookieExpired(true);
                    searchResult.setExpiredAccountId(accountId);
                    searchResult.setHasNextPage(false);
                    return searchResult;
                }
                if (!retStr.contains("SUCCESS")) {
                    log.error("闲鱼搜索API返回错误: {}", retStr);
                    // RGV587_ERROR 等风控/限流错误：闲鱼要求滑块验证或限流，提示用户稍后重试或更新Cookie
                    String friendlyMsg;
                    if (retStr.contains("RGV587_ERROR") || retStr.contains("被挤爆啦") || retStr.contains("baxia")) {
                        friendlyMsg = "闲鱼风控拦截，请稍后重试或更新Cookie后重试";
                        searchResult.setErrorEventType("captcha");
                    } else {
                        friendlyMsg = "闲鱼搜索失败：" + retStr;
                    }
                    searchResult.setErrorMessage(friendlyMsg);
                    searchResult.setHasNextPage(false);
                    return searchResult;
                }
            }

            // 提取商品列表
            JsonNode data = responseMap.get("data");
            if (data == null) {
                log.error("响应中没有data字段");
                searchResult.setErrorMessage("闲鱼搜索响应异常，请稍后重试");
                return searchResult;
            }

            // 提取分页信息
            JsonNode resultInfo = data.get("resultInfo");
            if (resultInfo != null) {
                JsonNode hasNextPageNode = resultInfo.get("hasNextPage");
                if (hasNextPageNode != null) {
                    searchResult.setHasNextPage(hasNextPageNode.asBoolean(false));
                }
                
                JsonNode searchResControlFields = resultInfo.get("searchResControlFields");
                if (searchResControlFields != null) {
                    JsonNode numFoundNode = searchResControlFields.get("numFound");
                    if (numFoundNode != null) {
                        searchResult.setTotalCount(numFoundNode.asInt(0));
                    }
                    // 如果 hasNextPage 没有从 resultInfo 获取到，从 searchResControlFields 获取
                    if (!searchResult.isHasNextPage()) {
                        JsonNode nextPageNode = searchResControlFields.get("nextPage");
                        if (nextPageNode != null) {
                            searchResult.setHasNextPage(nextPageNode.asBoolean(false));
                        }
                    }
                }
            }

            JsonNode resultList = data.get("resultList");
            if (resultList == null || !resultList.isArray()) {
                log.warn("响应中没有resultList字段或不是数组");
                // 无结果列表不一定是错误（可能关键词无匹配），返回空列表而非报错
                return searchResult;
            }

            List<Map<String, Object>> items = new ArrayList<>();
            for (JsonNode itemWrapper : resultList) {
                try {
                    Map<String, Object> itemMap = new HashMap<>();
                    
                    // 数据结构: resultList[].data.item.main
                    JsonNode itemMain = itemWrapper.path("data").path("item").path("main");
                    JsonNode clickParam = itemMain.path("clickParam").path("args");
                    JsonNode exContent = itemMain.path("exContent");
                    JsonNode detailParams = exContent.path("detailParams");
                    
                    // 提取基本信息
                    String itemId = clickParam.path("item_id").asText("");
                    itemMap.put("itemId", itemId);
                    String rawSellerToken = firstNonBlank(
                            clickParam.path("seller_id").asText(""),
                            exContent.path("jump2XianYuHao")
                                    .path("clickParam").path("args")
                                    .path("seller_id").asText(""));
                    String numericSellerId = firstNumericId(
                            clickParam.path("user_id").asText(""),
                            clickParam.path("userId").asText(""),
                            detailParams.path("userId").asText(""),
                            rawSellerToken);
                    itemMap.put("sellerId", numericSellerId);
                    itemMap.put("sellerToken",
                            numericIdOrNull(rawSellerToken) == null
                                    ? emptyToNull(rawSellerToken) : null);
                    itemMap.put("sellerNick", emptyToNull(firstNonBlank(
                            detailParams.path("userNick").asText(""),
                            exContent.path("userNickName").asText(""))));
                    
                    // 标题在 exContent.detailParams.title
                    String title = detailParams.path("title").asText("");
                    if (title.isEmpty()) {
                        title = clickParam.path("title").asText("");
                    }
                    itemMap.put("title", title);
                    
                    // 价格在 clickParam.args.price 或 exContent.detailParams.soldPrice
                    String price = clickParam.path("price").asText("0");
                    if (price.equals("0")) {
                        price = detailParams.path("soldPrice").asText("0");
                    }
                    itemMap.put("price", price);
                    
                    // 图片URL - 从 exContent 中获取或构建
                    String picUrl = exContent.path("picUrl").asText("");
                    if (picUrl.isEmpty()) {
                        picUrl = detailParams.path("picUrl").asText("");
                    }
                    if (picUrl.isEmpty() && !itemId.isEmpty()) {
                        picUrl = "https://img.alicdn.com/bao/uploaded/i" + itemId.substring(itemId.length()-1) + "/" + itemId + ".jpg";
                    }
                    itemMap.put("imageUrl", picUrl);
                    
                    // 想要人数 - 从 fishTags.r3 中提取
                    int wantCount = 0;
                    JsonNode r3Tags = exContent.path("fishTags").path("r3").path("tagList");
                    if (r3Tags.isArray()) {
                        for (JsonNode tag : r3Tags) {
                            String content = tag.path("data").path("content").asText("");
                            if (!content.contains("人想要")) continue;
                            try {
                                wantCount = Integer.parseInt(content.replace("人想要", "").replace("+", "").trim());
                            } catch (NumberFormatException e) {
                                // ignore
                            }
                            break;
                        }
                    }
                    itemMap.put("wantCount", wantCount);
                    
                    // 搜索 HAR 不返回浏览量，必须保持未知，不能伪装成 0。
                    itemMap.put("viewCount", null);
                    
                    // 地区
                    String area = exContent.path("area").asText("");
                    if (area.isEmpty()) {
                        area = clickParam.path("p_city").asText("");
                    }
                    itemMap.put("location", area);
                    
                    // 卖家信用（搜索API不返回此字段）
                    itemMap.put("sellerCredit", "");
                    
                    // 类目
                    String category = clickParam.path("cCatId").asText("");
                    itemMap.put("category", category);
                    
                    // 来源URL
                    itemMap.put("sourceUrl", "https://www.goofish.com/item?id=" + itemId);
                    
                    items.add(itemMap);
                } catch (Exception e) {
                    log.warn("解析单个商品失败", e);
                }
            }

            searchResult.setItems(items);
            log.info("解析到{}个商品, hasNextPage={}, totalCount={}", items.size(), searchResult.isHasNextPage(), searchResult.getTotalCount());
            return searchResult;

        } catch (Exception e) {
            log.error("调用闲鱼搜索API失败", e);
            searchResult.setErrorMessage("闲鱼搜索响应处理失败，请稍后重试");
            return searchResult;
        }
    }

    /**
     * 调用闲鱼「店铺商品」API（mtop.taobao.idle.user.tab.items）
     * <p>根据卖家 userId 拉取该店铺所有商品（支持分页）。用于商机发现的"按店铺搜索"。</p>
     * <p>响应结构参考闲鱼 PC 端个人主页，与搜索 API 不同：每个 item 直接有 itemId/title/price 等字段，
     * 数据路径常见为 data.items / data.itemList / data.cardList，多种结构都做兼容。</p>
     */
    private SearchResult callXianyuShopItemsApi(String userId, int pageNum, int pageSize, String cookieStrOverride, Long accountId) {
        SearchResult searchResult = new SearchResult();
        try {
            String cookiesStr = cookieStrOverride;
            if (cookiesStr == null || cookiesStr.isEmpty()) {
                XianyuCookie cookieEntry = getValidCookieEntry();
                if (cookieEntry != null) {
                    cookiesStr = cookieEntry.getCookieText();
                    if (accountId == null) {
                        accountId = cookieEntry.getXianyuAccountId();
                    }
                }
            }
            if (cookiesStr == null || cookiesStr.isEmpty()) {
                log.error("未找到有效的Cookie，无法调用店铺商品API");
                searchResult.setErrorMessage("没有可用的有效Cookie，请先在账号管理中更新Cookie");
                return searchResult;
            }
            Map<String, String> cookies = XianyuSignUtils.parseCookies(cookiesStr);
            if (!cookies.containsKey("_m_h5_tk") || cookies.get("_m_h5_tk").isEmpty()) {
                log.error("Cookie中缺少_m_h5_tk字段");
                searchResult.setErrorMessage("Cookie格式异常，缺少_m_h5_tk字段，请重新更新Cookie");
                return searchResult;
            }
            searchResult.setAccountIdUsed(accountId);

            Map<String, Object> dataMap = new HashMap<>();
            dataMap.put("userId", userId);
            dataMap.put("pageNumber", pageNum);
            dataMap.put("pageSize", pageSize);
            dataMap.put("needGroupInfo", true);

            log.info("调用闲鱼店铺商品API: userId={}, pageNumber={}, pageSize={}", userId, pageNum, pageSize);

            String response = XianyuApiUtils.callApi(
                "mtop.idle.web.xyh.item.list",
                dataMap,
                cookiesStr,
                "a21ybx.personal.0.0",
                "a21ybx.home.1.62455517"
            );

            if (response == null) {
                log.error("闲鱼店铺商品API返回空响应");
                searchResult.setErrorMessage("闲鱼店铺商品接口无响应，请稍后重试");
                return searchResult;
            }

            log.info("闲鱼店铺商品API响应长度: {}", response.length());
            if (log.isDebugEnabled()) {
                log.debug("闲鱼店铺商品｜ response => {}", objectMapper.writeValueAsString(response));
            }

            JsonNode responseMap = objectMapper.readTree(response);

            JsonNode ret = responseMap.get("ret");
            if (ret != null && ret.isArray() && ret.size() > 0) {
                String retStr = ret.get(0).asText();
                if (retStr.contains("SESSION_EXPIRED") || retStr.contains("FAIL_SESSION_EXPIRED") || retStr.contains("请登录")) {
                    log.error("闲鱼店铺商品API返回Cookie过期: {}, accountId={}", retStr, accountId);
                    searchResult.setCookieExpired(true);
                    searchResult.setExpiredAccountId(accountId);
                    searchResult.setHasNextPage(false);
                    return searchResult;
                }
                if (!retStr.contains("SUCCESS")) {
                    log.error("闲鱼店铺商品API返回错误: {}", retStr);
                    if (retStr.contains("RGV587_ERROR") || retStr.contains("被挤爆啦") || retStr.contains("baxia")) {
                        searchResult.setErrorEventType("captcha");
                        searchResult.setErrorMessage("闲鱼风控拦截，请稍后重试或更新Cookie后重试");
                    } else if (retStr.contains("USER_NOT_EXIST") || retStr.contains("用户不存在")) {
                        searchResult.setErrorMessage("店铺 userId 不存在或已注销，请检查链接是否正确");
                    } else if (isShopPageLimitRet(retStr)) {
                        searchResult.setErrorMessage(
                                "店铺商品分页参数超限（当前 pageNumber=" + pageNum
                                        + ", pageSize=" + pageSize
                                        + "），请缩小每页数量或从第 1 页重试");
                    } else {
                        searchResult.setErrorMessage("闲鱼店铺商品获取失败：" + retStr);
                    }
                    searchResult.setHasNextPage(false);
                    return searchResult;
                }
            }

            JsonNode data = responseMap.get("data");
            if (data == null) {
                log.error("店铺商品响应中没有data字段");
                searchResult.setErrorMessage("闲鱼店铺商品响应异常，请稍后重试");
                return searchResult;
            }

            // 分页信息：mtop.idle.web.xyh.item.list 实际字段为 nextPage
            JsonNode nextPageNode = data.path("nextPage");
            if (!nextPageNode.isMissingNode()) {
                searchResult.setHasNextPage(nextPageNode.asBoolean(false));
            }
            JsonNode totalNode = data.path("totalCount");
            if (totalNode.isMissingNode()) totalNode = data.path("total");
            if (!totalNode.isMissingNode()) {
                searchResult.setTotalCount(totalNode.asInt(0));
            }

            // 商品列表：data.cardList[].cardData
            JsonNode cardList = data.path("cardList");
            if (!cardList.isArray()) {
                log.warn("店铺商品响应中没有找到 cardList");
                return searchResult;
            }

            List<Map<String, Object>> items = new ArrayList<>();
            for (JsonNode card : cardList) {
                try {
                    JsonNode cardData = card.path("cardData");
                    if (cardData.isMissingNode() || cardData.size() == 0) continue;

                    Map<String, Object> itemMap = new HashMap<>();

                    // 优先从顶层字段取
                    String itemId = cardData.path("id").asText("");
                    if (itemId.isEmpty()) itemId = cardData.path("detailParams").path("itemId").asText("");

                    String title = cardData.path("title").asText("");
                    if (title.isEmpty()) title = cardData.path("detailParams").path("title").asText("");

                    // 价格：priceInfo.price（带 ¥ 前缀在 preText）
                    String price = cardData.path("priceInfo").path("price").asText("");
                    if (price.isEmpty()) price = cardData.path("detailParams").path("soldPrice").asText("");

                    // 图片：picInfo.picUrl
                    String picUrl = cardData.path("picInfo").path("picUrl").asText("");
                    if (picUrl.isEmpty()) picUrl = cardData.path("detailParams").path("picUrl").asText("");

                    // 类目
                    String category = String.valueOf(cardData.path("categoryId").asLong(0));

                    // 想要人数：itemLabelDataVO.labelData.r3.tagList[0].data.content 形如 "9人想要"
                    int wantCount = 0;
                    JsonNode r3Tags = cardData.path("itemLabelDataVO").path("labelData").path("r3").path("tagList");
                    if (r3Tags.isArray() && r3Tags.size() > 0) {
                        String content = r3Tags.get(0).path("data").path("content").asText("");
                        if (content.contains("人想要")) {
                            try {
                                wantCount = Integer.parseInt(content.replace("人想要", "").replace("+", "").trim());
                            } catch (NumberFormatException ignore) {}
                        }
                    }

                    // 卖家信用：详情接口才能拿到，这里用空占位
                    // 商品状态：itemStatus 0=在售 1=已售
                    int itemStatus = cardData.path("itemStatus").asInt(0);

                    if (itemId.isEmpty()) continue;

                    if (picUrl != null && !picUrl.isEmpty() && !picUrl.startsWith("http")) {
                        picUrl = "https:" + picUrl;
                    }

                    itemMap.put("itemId", itemId);
                    itemMap.put("sellerId", userId);
                    itemMap.put("title", title);
                    itemMap.put("price", price);
                    itemMap.put("imageUrl", picUrl);
                    itemMap.put("wantCount", wantCount);
                    itemMap.put("viewCount", null);
                    itemMap.put("location", "");
                    itemMap.put("sellerCredit", "");
                    itemMap.put("category", category);
                    itemMap.put("sourceUrl", "https://www.goofish.com/item?id=" + itemId);

                    items.add(itemMap);
                } catch (Exception e) {
                    log.warn("解析单个店铺商品失败", e);
                }
            }

            searchResult.setItems(items);
            log.info("店铺商品解析到{}个商品, hasNextPage={}, totalCount={}", items.size(), searchResult.isHasNextPage(), searchResult.getTotalCount());
            return searchResult;

        } catch (Exception e) {
            log.error("调用闲鱼店铺商品API失败", e);
            searchResult.setErrorMessage("闲鱼店铺商品响应处理失败，请稍后重试");
            return searchResult;
        }
    }

    /**
     * 解析价格字符串
     */
    private Double parsePrice(String priceStr) {
        try {
            if (priceStr == null || priceStr.isEmpty()) {
                return 0.0;
            }
            // 移除可能的货币符号
            priceStr = priceStr.replace("¥", "").replace("￥", "").trim();
            return Double.parseDouble(priceStr);
        } catch (Exception e) {
            log.warn("解析价格失败: {}", priceStr);
            return 0.0;
        }
    }

    @Override
    public ResultObject<OpportunitySearchPageRespDTO> search(OpportunitySearchReqDTO reqDTO) {
        try {
            log.info("搜索商机商品: keyword={}, sourceType={}, userId={}, accountId={}",
                    reqDTO.getKeyword(), reqDTO.getSourceType(), reqDTO.getUserId(), reqDTO.getAccountId());

            // 店铺模式（sourceType=shop）：走店铺商品 API，需要 userId
            if ("shop".equalsIgnoreCase(reqDTO.getSourceType())) {
                if (reqDTO.getUserId() == null || reqDTO.getUserId().isEmpty()) {
                    return ResultObject.failed("店铺模式下需要提供卖家 userId，请粘贴有效的店铺链接");
                }
            } else {
                // 商品关键词模式：必须有关键词
                if (reqDTO.getKeyword() == null || reqDTO.getKeyword().isEmpty()) {
                    return ResultObject.failed("关键词不能为空");
                }
            }

            // 如果有指定账号ID，使用该账号的Cookie搜索
            String cookiesStr = null;
            if (reqDTO.getAccountId() != null) {
                cookiesStr = getCookieByAccountId(reqDTO.getAccountId());
                if (cookiesStr == null || cookiesStr.isEmpty()) {
                    String msg = "账号ID=" + reqDTO.getAccountId() + " 的Cookie不存在或已失效，请先更新Cookie";
                    log.warn(msg);
                    // Cookie已失效：方案A —— emitEvent(写日志+分发渠道+SSE推送) + 返回带event标记的失败响应
                    String contextKey = "accountId:" + reqDTO.getAccountId();
                    try {
                        XianyuAccount account = accountMapper.selectById(reqDTO.getAccountId());
                        String accountNote = account != null ? account.getAccountNote() : String.valueOf(reqDTO.getAccountId());
                        notificationService.emitEvent("cookie_expire", "Cookie过期",
                                "账号 " + accountNote + " 的Cookie已过期或不存在，无法搜索商机商品",
                                contextKey);
                    } catch (Exception e) {
                        log.warn("商机搜索Cookie过期通知失败", e);
                    }
                    return ResultObject.failedWithEvent(msg, "cookie_expire", contextKey);
                }
            }

            // 根据 sourceType 选择不同的闲鱼 API
            SearchResult searchResult;
            int effectivePageSize;
            if ("shop".equalsIgnoreCase(reqDTO.getSourceType())) {
                // 店铺模式：xyh.item.list 对 pageSize 更严，规范化后再请求，超限时自动降级重试
                effectivePageSize = normalizeShopPageSize(reqDTO.getPageSize());
                int pageNum = reqDTO.getPageNum() == null || reqDTO.getPageNum() < 1 ? 1 : reqDTO.getPageNum();
                searchResult = callXianyuShopItemsApi(
                    reqDTO.getUserId(),
                    pageNum,
                    effectivePageSize,
                    cookiesStr,
                    reqDTO.getAccountId()
                );
                if (isShopPageLimitError(searchResult)
                        && effectivePageSize > SHOP_PAGE_SIZE_FALLBACK) {
                    log.warn("店铺商品API pageSize={} 超限，降级为 {} 重试: userId={}",
                            effectivePageSize, SHOP_PAGE_SIZE_FALLBACK, reqDTO.getUserId());
                    effectivePageSize = SHOP_PAGE_SIZE_FALLBACK;
                    searchResult = callXianyuShopItemsApi(
                        reqDTO.getUserId(),
                        pageNum,
                        effectivePageSize,
                        cookiesStr,
                        reqDTO.getAccountId()
                    );
                }
                searchResult.setPageSizeUsed(effectivePageSize);
            } else {
                // 关键词模式：原搜索 API
                effectivePageSize = reqDTO.getPageSize() == null || reqDTO.getPageSize() < 1
                        ? KEYWORD_PAGE_SIZE_DEFAULT : reqDTO.getPageSize();
                searchResult = callXianyuSearchApi(
                    reqDTO.getKeyword(),
                    reqDTO.getPageNum(),
                    effectivePageSize,
                    cookiesStr,
                    reqDTO.getAccountId()
                );
                searchResult.setPageSizeUsed(effectivePageSize);
            }

            // 闲鱼API返回SESSION_EXPIRED等：方案A —— 业务处理(更新Cookie状态) + emitEvent + failedWithEvent
            if (searchResult.isCookieExpired()) {
                Long expiredAccountId = searchResult.getExpiredAccountId();
                String contextKey = expiredAccountId != null ? "accountId:" + expiredAccountId : null;
                if (expiredAccountId != null) {
                    try {
                        // 1. 业务处理：更新Cookie状态为过期（2=过期），留在检测模块
                        accountService.updateCookieStatus(expiredAccountId, 2);
                        XianyuAccount account = accountMapper.selectById(expiredAccountId);
                        String accountNote = account != null && account.getAccountNote() != null && !account.getAccountNote().isEmpty()
                                ? account.getAccountNote() : String.valueOf(expiredAccountId);
                        // 2. 事件上报：emitEvent 写日志 + 分发渠道 + SSE 推送
                        notificationService.emitEvent("cookie_expire", "Cookie过期",
                                "账号 " + accountNote + " 的Cookie已过期，无法搜索商机商品，请更新Cookie",
                                contextKey);
                        log.warn("【账号{}】商机搜索检测到Cookie过期，已发通知并标记Cookie状态", expiredAccountId);
                    } catch (Exception e) {
                        log.warn("商机搜索处理Cookie过期通知失败", e);
                    }
                }
                // 3. 返回带 event 标记的失败响应（告知前端拦截器勿重复弹 Toast，由 SSE 推送统一弹）
                return ResultObject.failedWithEvent("账号Cookie已过期，请更新Cookie后重试", "cookie_expire", contextKey);
            }

            // 闲鱼API返回非SUCCESS（风控/限流/格式异常等）：返回失败提示，触发前端toast
            if (searchResult.getErrorMessage() != null && !searchResult.getErrorMessage().isEmpty()) {
                // 风控错误(captcha)走统一通知：emitEvent + failedWithEvent
                if (searchResult.getErrorEventType() != null) {
                    String ctx = reqDTO.getAccountId() != null ? "accountId:" + reqDTO.getAccountId() : null;
                    try {
                        notificationService.emitEvent(searchResult.getErrorEventType(), "触发风控验证",
                                searchResult.getErrorMessage(), ctx);
                    } catch (Exception e) {
                        log.warn("商机搜索风控通知失败", e);
                    }
                    return ResultObject.failedWithEvent(searchResult.getErrorMessage(), searchResult.getErrorEventType(), ctx);
                }
                return ResultObject.failed(searchResult.getErrorMessage());
            }

            // 直接转换为响应DTO返回，不存数据库
            List<OpportunitySearchRespDTO> respList = new ArrayList<>();
            for (Map<String, Object> item : searchResult.getItems()) {
                OpportunitySearchRespDTO resp = new OpportunitySearchRespDTO();
                resp.setItemId((String) item.get("itemId"));
                resp.setId(null);
                resp.setTitle((String) item.get("title"));
                resp.setPrice(parsePrice((String) item.get("price")));
                resp.setImageUrl((String) item.get("imageUrl"));
                resp.setWantCount((Integer) item.get("wantCount"));
                resp.setViewCount((Integer) item.get("viewCount"));
                resp.setLocation((String) item.get("location"));
                resp.setSellerId((String) item.get("sellerId"));
                resp.setSellerToken((String) item.get("sellerToken"));
                resp.setSellerNick((String) item.get("sellerNick"));
                resp.setSellerCredit((String) item.get("sellerCredit"));
                resp.setCategory((String) item.get("category"));
                resp.setSourceUrl((String) item.get("sourceUrl"));
                resp.setSourceType(reqDTO.getSourceType() != null ? reqDTO.getSourceType() : "keyword");
                // 搜索接口不提供发布时间，不能用当前抓取时间冒充发布时间。
                resp.setCreatedTime(null);
                respList.add(resp);
            }

            // 构建分页响应
            int pageSizeForResp = searchResult.getPageSizeUsed() != null
                    ? searchResult.getPageSizeUsed()
                    : (reqDTO.getPageSize() != null ? reqDTO.getPageSize() : KEYWORD_PAGE_SIZE_DEFAULT);
            int currentPage = reqDTO.getPageNum() == null || reqDTO.getPageNum() < 1 ? 1 : reqDTO.getPageNum();
            OpportunitySearchPageRespDTO pageResp = new OpportunitySearchPageRespDTO();
            pageResp.setList(respList);
            pageResp.setHasNextPage(searchResult.isHasNextPage());
            pageResp.setTotalCount(searchResult.getTotalCount());
            pageResp.setCurrentPage(currentPage);
            pageResp.setPageSize(pageSizeForResp);
            pageResp.setAccountIdUsed(searchResult.getAccountIdUsed());

            // 计算总页数
            if (searchResult.getTotalCount() > 0 && pageSizeForResp > 0) {
                int totalPage = (int) Math.ceil((double) searchResult.getTotalCount() / pageSizeForResp);
                pageResp.setTotalPage(totalPage);
            } else {
                // 如果没有总数信息，根据 hasNextPage 估算
                pageResp.setTotalPage(searchResult.isHasNextPage() ? currentPage + 1 : currentPage);
            }

            return ResultObject.success(pageResp);
        } catch (Exception e) {
            log.error("搜索商机商品失败", e);
            return ResultObject.failed("搜索失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<OpportunityAnalyzeRespDTO> analyze(OpportunityAnalyzeReqDTO reqDTO) {
        try {
            String keyword = reqDTO.getResearchKeyword();
            if (keyword == null || keyword.isBlank()) keyword = reqDTO.getTitle();
            if (keyword == null || keyword.isBlank()) {
                return ResultObject.failed("调研关键词不能为空");
            }
            keyword = keyword.trim();
            log.info("分析商机样本: keyword={}, itemId={}, accountId={}",
                    keyword, reqDTO.getItemId(), reqDTO.getAccountId());

            LinkedHashMap<String, Map<String, Object>> samples = new LinkedHashMap<>();
            boolean partial = false;
            int totalCount = 0;
            for (int page = 1; page <= 3; page++) {
                SearchResult pageResult = callXianyuSearchApi(
                        keyword, page, 10, null, reqDTO.getAccountId());
                if (pageResult.getErrorMessage() != null || pageResult.isCookieExpired()) {
                    partial = !samples.isEmpty();
                    if (samples.isEmpty()) {
                        return ResultObject.failed(pageResult.isCookieExpired()
                                ? "账号 Cookie 已过期，请更新后重试"
                                : pageResult.getErrorMessage());
                    }
                    break;
                }
                totalCount = Math.max(totalCount, pageResult.getTotalCount());
                for (Map<String, Object> item : pageResult.getItems()) {
                    String itemId = String.valueOf(item.get("itemId"));
                    if (itemId.isBlank() || "null".equals(itemId)
                            || itemId.equals(reqDTO.getItemId())) continue;
                    samples.putIfAbsent(itemId, item);
                }
                if (!pageResult.isHasNextPage()) break;
                if (page < 3) {
                    Thread.sleep(ThreadLocalRandom.current().nextLong(300, 701));
                }
            }

            List<Double> prices = samples.values().stream()
                    .map(item -> parsePrice(String.valueOf(item.get("price"))))
                    .filter(value -> value != null && value > 0)
                    .sorted()
                    .toList();
            List<Double> wants = samples.values().stream()
                    .map(item -> item.get("wantCount"))
                    .filter(Number.class::isInstance)
                    .map(Number.class::cast)
                    .map(Number::doubleValue)
                    .filter(value -> value > 0)
                    .sorted()
                    .toList();
            if (prices.isEmpty()) {
                return ResultObject.failed("有效竞品样本不足，建议调整调研关键词");
            }

            OpportunityAnalyzeRespDTO resp = new OpportunityAnalyzeRespDTO();
            resp.setSampleCount(prices.size());
            resp.setTotalCount(totalCount);
            resp.setMinPrice(prices.get(0));
            resp.setPriceP25(percentile(prices, 0.25));
            resp.setPriceMedian(percentile(prices, 0.50));
            resp.setPriceP75(percentile(prices, 0.75));
            resp.setMaxPrice(prices.get(prices.size() - 1));
            resp.setAvgPrice(prices.stream().mapToDouble(Double::doubleValue).average().orElse(0));
            resp.setCurrentPricePercentile(rankPercentile(prices, reqDTO.getPrice()));
            resp.setWantMedian(wants.isEmpty() ? null : percentile(wants, 0.50));
            resp.setWantP75(wants.isEmpty() ? null : percentile(wants, 0.75));
            resp.setCurrentWantPercentile(rankPercentile(
                    wants, reqDTO.getWantCount() == null ? null : reqDTO.getWantCount().doubleValue()));
            resp.setConfidence(prices.size() >= 20 ? "high" : prices.size() >= 10 ? "medium" : "low");
            resp.setPartial(partial);
            resp.setAnalyzedAt(getCurrentTimeString());
            resp.setActiveCount(totalCount > 0 ? totalCount : prices.size());
            resp.setAiSummary(String.format(
                    "基于“%s”的 %d 条有效竞品样本生成；结果反映当前搜索截面，不代表真实销量或利润。",
                    keyword, prices.size()));
            resp.setEstimatedProfitRate(null);
            resp.setDemandHeat(null);
            return ResultObject.success(resp);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ResultObject.failed("分析已中断");
        } catch (Exception e) {
            log.error("分析商机样本失败: title={}", reqDTO.getTitle(), e);
            return ResultObject.failed("分析失败: " + e.getMessage());
        }
    }

    static Double percentile(List<Double> sortedValues, double percentile) {
        if (sortedValues == null || sortedValues.isEmpty()) return null;
        double index = (sortedValues.size() - 1) * percentile;
        int lower = (int) Math.floor(index);
        int upper = (int) Math.ceil(index);
        if (lower == upper) return sortedValues.get(lower);
        double weight = index - lower;
        return sortedValues.get(lower) * (1 - weight) + sortedValues.get(upper) * weight;
    }

    static Double rankPercentile(List<Double> sortedValues, Double currentValue) {
        if (sortedValues == null || sortedValues.isEmpty() || currentValue == null) return null;
        long notGreater = sortedValues.stream().filter(value -> value <= currentValue).count();
        return notGreater * 100.0 / sortedValues.size();
    }

    /**
     * 调用AI API进行商品分析（返回JSON格式）
     */
    private String callAiForAnalysis(OpportunityProduct product) {
        try {
            ChatClient chatClient = dynamicAIChatClientManager.getChatClient();
            if (chatClient == null) {
                log.warn("AI服务未配置或不可用，使用默认分析");
                String safeTitle = product.getTitle() != null ? product.getTitle().replace("%", "%%") : "未知商品";
                String safeCategory = product.getCategory() != null ? product.getCategory().replace("%", "%%") : "其他";
                return String.format(
                    "{\"analysis\":\"%s 是一款在 %s 类目中表现突出的商品，当前售价 ¥%s，市场需求热度较高，建议关注。\",\"recommendedPrice\":%.2f,\"priceRange\":[%.2f,%.2f],\"profitRate\":35.0,\"hotPoints\":[\"市场需求稳定\",\"竞品数量适中\",\"利润空间可观\"],\"reason\":\"基于当前售价和市场行情的保守定价\"}",
                    safeTitle, 
                    safeCategory,
                    product.getPrice(),
                    product.getPrice() * 0.95,
                    product.getPrice() * 0.8,
                    product.getPrice() * 1.5
                );
            }

            // 转义产品信息中的特殊字符，避免影响String.format
            String safeTitle = product.getTitle() != null ? product.getTitle().replace("%", "%%") : "未知商品";
            String safeCategory = product.getCategory() != null ? product.getCategory().replace("%", "%%") : "未知";
            String safeLocation = product.getLocation() != null ? product.getLocation().replace("%", "%%") : "未知";

            String prompt = String.format(
                "你是一个闲鱼电商定价专家。请分析以下商品并给出专业的定价建议。\n\n" +
                "【商品信息】\n" +
                "商品名称：%s\n" +
                "当前售价：%s元\n" +
                "类目：%s\n" +
                "发货地：%s\n" +
                "想要人数：%d\n" +
                "浏览量：%d\n\n" +
                "【分析要求】\n" +
                "1. 分析该商品的市场需求和竞争情况\n" +
                "2. 根据当前售价、想要人数、浏览量等数据，给出合理的推荐售价\n" +
                "3. 想要人数多、浏览量高说明需求旺盛，可以适当提价\n" +
                "4. 想要人数少、浏览量低说明需求不足，建议降价促销\n" +
                "5. 给出最低可接受价和最高可售价的区间\n\n" +
                "【返回格式】严格返回JSON，不要有其他内容：\n" +
                "{\"analysis\":\"市场分析(100字内)\",\"recommendedPrice\":推荐售价(数字,单位元),\"priceRange\":[最低价,最高价],\"profitRate\":预估利润率(百分比数字,如35.5表示35.5%%),\"hotPoints\":[\"卖点1\",\"卖点2\",\"卖点3\"],\"reason\":\"定价理由(50字内)\"}",
                safeTitle,
                product.getPrice(),
                safeCategory,
                safeLocation,
                product.getWantCount() != null ? product.getWantCount() : 0,
                product.getViewCount() != null ? product.getViewCount() : 0
            );
            log.debug("analysis prompt | {}", prompt);
            String result = chatClient.prompt()
                    .user(prompt)
                    .call()
                    .content();
            log.info("AI分析完成: productId={}, 结果长度={}", product.getId(), result != null ? result.length() : 0);
            
            // 清理可能的markdown代码块标记
            if (result != null) {
                result = result.trim();
                if (result.startsWith("```json")) {
                    result = result.substring(7);
                } else if (result.startsWith("```")) {
                    result = result.substring(3);
                }
                if (result.endsWith("```")) {
                    result = result.substring(0, result.length() - 3);
                }
                result = result.trim();
            }
            
            return result;
        } catch (Exception e) {
            log.error("调用AI分析失败", e);
            String safeErrorMsg = e.getMessage() != null ? e.getMessage().replace("\"", "\\\"").replace("%", "%%") : "未知错误";
            return String.format(
                "{\"analysis\":\"AI分析暂时不可用：%s\",\"recommendedPrice\":%.2f,\"priceRange\":[%.2f,%.2f],\"profitRate\":35.0,\"hotPoints\":[\"暂无数据\"],\"reason\":\"AI服务异常，使用默认定价\"}",
                safeErrorMsg,
                product.getPrice() * 0.95,
                product.getPrice() * 0.8,
                product.getPrice() * 1.5
            );
        }
    }

    /**
     * 调用AI API进行标题和描述改写
     */
    private String[] callAiForRewrite(OpportunityProduct product) {
        try {
            ChatClient chatClient = dynamicAIChatClientManager.getChatClient();
            if (chatClient == null) {
                log.warn("AI服务未配置或不可用，使用默认改写");
                return new String[]{
                    "【优质好物】" + product.getTitle() + " 性价比超高",
                    product.getTitle() + "，品质保证，假一赔十。现在下单享超值优惠！"
                };
            }

            // 转义产品信息中的特殊字符，避免影响String.format
            String safeTitle = product.getTitle() != null ? product.getTitle().replace("%", "%%") : "未知商品";
            String safeCategory = product.getCategory() != null ? product.getCategory().replace("%", "%%") : "其他";

            String prompt = String.format(
                "请为以下闲鱼商品改写标题和描述，使其更吸引买家：\n\n" +
                "原标题：%s\n" +
                "价格：%s元\n" +
                "类目：%s\n\n" +
                "要求：\n" +
                "1. 标题要简洁有吸引力，不超过30字，包含【】等符号增加视觉效果\n" +
                "描述要详细真实，不超过150字，突出商品卖点和优势\n\n" +
                "请严格按照以下格式返回（不要添加任何其他内容）：\n" +
                "标题：[改写后的标题]\n" +
                "描述：[改写后的描述]",
                safeTitle,
                product.getPrice(),
                safeCategory
            );
            log.debug("rewrite prompt | {}",prompt);
            String result = chatClient.prompt()
                    .user(prompt)
                    .call()
                    .content();
            
            log.info("AI改写完成: productId={}", product.getId());
            return parseRewriteResult(result, product.getTitle());
        } catch (Exception e) {
            log.error("调用AI改写失败", e);
            return new String[]{
                "【优质好物】" + product.getTitle(),
                product.getTitle() + "，品质保证，欢迎选购！"
            };
        }
    }

    /**
     * 解析AI改写结果
     */
    private String[] parseRewriteResult(String result, String originalTitle) {
        String title = originalTitle;
        String desc = "";
        
        if (result != null) {
            String[] lines = result.split("\n");
            for (String line : lines) {
                if (line.startsWith("标题：") || line.startsWith("标题:")) {
                    title = line.substring(line.indexOf("：") + 1).trim();
                    if (title.isEmpty() && line.contains(":")) {
                        title = line.substring(line.indexOf(":") + 1).trim();
                    }
                } else if (line.startsWith("描述：") || line.startsWith("描述:")) {
                    desc = line.substring(line.indexOf("：") + 1).trim();
                    if (desc.isEmpty() && line.contains(":")) {
                        desc = line.substring(line.indexOf(":") + 1).trim();
                    }
                }
            }
        }
        
        if (title.isEmpty()) {
            title = "【优质好物】" + originalTitle;
        }
        if (desc.isEmpty()) {
            desc = originalTitle + "，品质保证，欢迎选购！";
        }
        
        return new String[]{title, desc};
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ResultObject<OpportunityRewriteRespDTO> rewrite(OpportunityRewriteReqDTO reqDTO) {
        try {
            log.info("AI改写商品: productId={}", reqDTO.getProductId());

            OpportunityProduct product = productMapper.selectById(reqDTO.getProductId());
            if (product == null) {
                return ResultObject.failed("商品不存在");
            }

            // 查询分析结果
            LambdaQueryWrapper<OpportunityAnalysis> queryWrapper = new LambdaQueryWrapper<>();
            queryWrapper.eq(OpportunityAnalysis::getProductId, reqDTO.getProductId());
            OpportunityAnalysis analysis = analysisMapper.selectOne(queryWrapper);

            // 调用AI改写
            String[] rewritten = callAiForRewrite(product);
            String rewrittenTitle = rewritten[0];
            String rewrittenDesc = rewritten[1];

            if (analysis != null) {
                analysis.setRewrittenTitle(rewrittenTitle);
                analysis.setRewrittenDesc(rewrittenDesc);
                analysisMapper.updateById(analysis);
            } else {
                analysis = new OpportunityAnalysis();
                analysis.setProductId(reqDTO.getProductId());
                analysis.setRewrittenTitle(rewrittenTitle);
                analysis.setRewrittenDesc(rewrittenDesc);
                analysis.setCreatedTime(getCurrentTimeString());
                analysisMapper.insert(analysis);
            }

            OpportunityRewriteRespDTO resp = new OpportunityRewriteRespDTO();
            resp.setRewrittenTitle(rewrittenTitle);
            resp.setRewrittenDesc(rewrittenDesc);

            return ResultObject.success(resp);
        } catch (Exception e) {
            log.error("AI改写商品失败: productId={}", reqDTO.getProductId(), e);
            return ResultObject.failed("改写失败: " + e.getMessage());
        }
    }

    /**
     * 异步发布到闲鱼，立即返回taskId
     */
    public String publishAsync(OpportunityPublishReqDTO reqDTO) {
        AsyncTask task = asyncTaskService.createTask("publish_opportunity", "发布: " + reqDTO.getTitle(),
                reqDTO.getAccountId() != null ? Long.parseLong(reqDTO.getAccountId().trim()) : null, 1);
        self.executePublishAsync(task.getTaskId(), reqDTO);
        return task.getTaskId();
    }

    @Async
    public void executePublishAsync(String taskId, OpportunityPublishReqDTO reqDTO) {
        try {
            ResultObject<OpportunityPublishRespDTO> result = publish(reqDTO);
            OpportunityPublishRespDTO data = result.getData();
            if (result.getCode() == 200 && data != null && data.getSuccess()) {
                asyncTaskService.updateProgress(taskId, 1, 0, data.getPublishUrl(), null);
                asyncTaskService.completeTask(taskId);
            } else {
                String msg = data != null ? data.getMessage() : result.getMsg();
                asyncTaskService.updateProgress(taskId, 0, 1, null, msg);
                asyncTaskService.failTask(taskId, msg);
            }
        } catch (Exception e) {
            log.error("异步发布失败", e);
            asyncTaskService.updateProgress(taskId, 0, 1, null, e.getMessage());
            asyncTaskService.failTask(taskId, e.getMessage());
        }
    }

    @Override
    public ResultObject<OpportunityPublishRespDTO> publish(OpportunityPublishReqDTO reqDTO) {
        try {
            log.info("发布商品到闲鱼: title={}, accountId={}", reqDTO.getTitle(), reqDTO.getAccountId());

            // 获取账号Cookie
            if (reqDTO.getAccountId() == null || reqDTO.getAccountId().trim().isEmpty()) {
                return ResultObject.failed("账号ID不能为空，请先添加闲鱼账号");
            }
            Long accountId;
            try {
                accountId = Long.parseLong(reqDTO.getAccountId().trim());
            } catch (NumberFormatException e) {
                log.error("账号ID格式无效: {}", reqDTO.getAccountId());
                return ResultObject.failed("账号ID格式无效: " + reqDTO.getAccountId());
            }
            String cookieStr = getCookieByAccountId(accountId);
            if (cookieStr == null || cookieStr.isEmpty()) {
                return ResultObject.failed("账号Cookie不存在或已失效，请先更新Cookie");
            }

            // 构建图片URL列表
            List<String> imageUrls = new ArrayList<>();
            if (reqDTO.getImageUrls() != null) {
                reqDTO.getImageUrls().stream()
                        .filter(Objects::nonNull)
                        .map(String::trim)
                        .filter(url -> !url.isEmpty())
                        .limit(9)
                        .forEach(imageUrls::add);
            }
            if (imageUrls.isEmpty() && reqDTO.getImageUrl() != null && !reqDTO.getImageUrl().isEmpty()) {
                String imageUrl = reqDTO.getImageUrl();
                imageUrls.add(imageUrl);
            }
            if (imageUrls.isEmpty()) {
                return ResultObject.failed("商品图片不能为空");
            }

            // 构建商品数据
            Map<String, Object> itemData = new HashMap<>();
            itemData.put("images", imageUrls);
            itemData.put("title", reqDTO.getTitle());
            itemData.put("description", reqDTO.getDescription());
            itemData.put("price", reqDTO.getPrice());
            itemData.put("address", "南京"); // 默认地址，后续可从地址池获取

            // 调用 Playwright 发布
            XianyuBrowserPublisher.PublishResult publishResult = xianyuBrowserPublisher.publishItem(itemData, cookieStr, accountId);

            // 构建响应
            OpportunityPublishRespDTO resp = new OpportunityPublishRespDTO();
            resp.setSuccess(publishResult.isSuccess());
            resp.setMessage(publishResult.getMessage());
            resp.setPublishUrl(publishResult.getItemUrl());

            if (publishResult.isSuccess()) {
                log.info("商品发布成功: title={}, itemUrl={}", reqDTO.getTitle(), publishResult.getItemUrl());
                // 发布后自动同步商品列表（异步，不阻塞）
                syncAccountItems(accountId);
            } else {
                log.warn("商品发布失败: title={}, message={}", reqDTO.getTitle(), publishResult.getMessage());
            }

            return ResultObject.success(resp);
        } catch (Exception e) {
            log.error("发布商品失败: title={}", reqDTO.getTitle(), e);
            return ResultObject.failed("发布失败: " + e.getMessage());
        }
    }

    /**
     * 根据账号ID获取Cookie
     */
    private String getCookieByAccountId(Long accountId) {
        try {
            LambdaQueryWrapper<XianyuCookie> cookieQuery = new LambdaQueryWrapper<>();
            cookieQuery.eq(XianyuCookie::getXianyuAccountId, accountId)
                    .eq(XianyuCookie::getCookieStatus, 1) // 只查询有效的Cookie
                    .orderByDesc(XianyuCookie::getCreatedTime)
                    .last("LIMIT 1");
            XianyuCookie cookie = cookieMapper.selectOne(cookieQuery);
            return cookie != null ? cookie.getCookieText() : null;
        } catch (Exception e) {
            log.error("获取Cookie失败: accountId={}", accountId, e);
            return null;
        }
    }

    @Override
    public ResultObject<List<OpportunityTrendRespDTO>> getTrends() {
        try {
            log.info("获取热门趋势");
            // 商机搜索已不落库，旧表无法代表实时趋势。保留兼容接口但不生成模拟值。
            return ResultObject.success(List.of());
        } catch (Exception e) {
            log.error("获取热门趋势失败", e);
            return ResultObject.failed("获取趋势失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<OpportunityStatsRespDTO> getStats() {
        try {
            log.info("获取商机统计数据");

            long totalProducts = productMapper.selectCount(null);
            long analyzedCount = productMapper.selectCount(
                new LambdaQueryWrapper<OpportunityProduct>().eq(OpportunityProduct::getStatus, 1)
            );
            long publishedCount = productMapper.selectCount(
                new LambdaQueryWrapper<OpportunityProduct>().eq(OpportunityProduct::getStatus, 2)
            );

            OpportunityStatsRespDTO stats = new OpportunityStatsRespDTO();
            stats.setTotalProducts(Math.toIntExact(totalProducts));
            stats.setAnalyzedCount(Math.toIntExact(analyzedCount));
            stats.setPublishedCount(Math.toIntExact(publishedCount));
            stats.setTrendingCount(null);
            stats.setAvgProfitRate(null);

            return ResultObject.success(stats);
        } catch (Exception e) {
            log.error("获取商机统计数据失败", e);
            return ResultObject.failed("获取统计失败: " + e.getMessage());
        }
    }

    /**
     * 发布后自动同步商品列表
     */
    private void syncAccountItems(Long accountId) {
        try {
            log.info("发布后自动同步账号 {} 的商品列表", accountId);
            AllItemsReqDTO syncReq = new AllItemsReqDTO();
            syncReq.setXianyuAccountId(accountId);
            syncReq.setPageSize(50);
            syncReq.setMaxPages(1);
            itemService.refreshItems(syncReq);
            log.info("商品同步完成: accountId={}", accountId);
        } catch (Exception e) {
            log.warn("商品同步失败，不影响发布结果: accountId={}, error={}", accountId, e.getMessage());
        }
    }
}
