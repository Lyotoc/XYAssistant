package com.feijimiao.xianyuassistant.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.feijimiao.xianyuassistant.controller.dto.XianyuPoiAddressRespDTO;
import com.feijimiao.xianyuassistant.entity.PublishLog;
import com.feijimiao.xianyuassistant.utils.SessionCookieJar;
import com.feijimiao.xianyuassistant.utils.XianyuSignUtils;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/** Fast, browser-free publisher for the goofish PC MTOP publish flow. */
@Slf4j
@Service
public class XianyuApiPublisher {
    private static final String APP_KEY = "34839810";
    private static final String MTOP_HOST = "https://h5api.m.goofish.com/h5/";
    private static final String UPLOAD_URL = "https://stream-upload.goofish.com/api/upload.api?floderId=0&appkey=xy_chat&_input_charset=utf-8";
    private static final MediaType IMAGE_JPEG = MediaType.parse("image/jpeg");
    private static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;
    private static final Map<Long, ReentrantLock> ACCOUNT_LOCKS = new ConcurrentHashMap<>();

    @Autowired private AccountService accountService;
    @Autowired private PublishAddressService publishAddressService;
    @Autowired private PublishLogService publishLogService;
    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${xianyu.publish.upload-field:file}")
    private String uploadField;

    @Value("${publish.image.upload-dir:uploads/publish}")
    private String publishImageUploadDir;

    public Attempt publish(Map<String, Object> itemData, String initialCookie, Long accountId) {
        ReentrantLock lock = ACCOUNT_LOCKS.computeIfAbsent(accountId, ignored -> new ReentrantLock());
        lock.lock();
        PublishLog publishLog = null;
        SessionCookieJar jar = new SessionCookieJar(initialCookie);
        try {
            String title = text(itemData.get("title"));
            validate(itemData, initialCookie);
            publishLog = publishLogService.createLog(accountId, title, "publishing");
            OkHttpClient client = jar.createHttpClient();

            List<ImageData> mainImages = prepareImages(itemData.get("images"), client, jar);
            JsonNode recommend = callMtop(client, jar, "mtop.taobao.idle.kgraph.property.recommend", "2.0",
                    recommendBody(itemData, mainImages));
            checkResponse(recommend, "category");

            JsonNode category = selectCategory(recommend.path("data"), text(itemData.get("categoryName")));
            if (category == null) throw new PublishException("CATEGORY_NOT_FOUND", "闲鱼未返回可用分类");
            List<Map<String, Object>> labels = new ArrayList<>();
            labels.add(categoryLabel(category));

            String brand = text(itemData.get("brand"));
            if (!brand.isBlank()) {
                JsonNode brandValue = findPropertyValue(recommend.path("data"), "20000", brand);
                if (brandValue == null) {
                    JsonNode search = callMtop(client, jar, "mtop.taobao.idle.kgraph.property.search", "1.0",
                            brandSearchBody(itemData, category, brand));
                    checkResponse(search, "brand");
                    brandValue = findValue(search.path("data"), brand);
                    if (brandValue == null) brandValue = findValue(search.path("data"), "其他");
                }
                if (brandValue == null) throw new PublishException("BRAND_NOT_FOUND", "当前分类不支持品牌：" + brand);
                labels.add(valueLabel(category, "20000", "品牌", brandValue));
            }

            String unb = cookieValue(jar, "unb");
            if (unb.isBlank()) throw new PublishException("COOKIE_EXPIRED", "Cookie中缺少unb");
            JsonNode badwords = callMtop(client, jar, "mtop.taobao.idleitem.badwords.prepubcheck", "2.0",
                    Map.of("title", title, "scene", "pcPublish", "sessionId", System.currentTimeMillis() + unb));
            checkResponse(badwords, "badwords");

            Map<String, Object> address = resolveAddress(itemData, accountId);
            Map<String, Object> publishBody = buildPublishBody(itemData, mainImages, category, labels, address, client, jar);

            Map<String, Object> cardBody = new LinkedHashMap<>();
            cardBody.put("cpvList", mapper.writeValueAsString(
                    List.of(Map.of("cardData", mapper.convertValue(category, Map.class)))));
            Map<String, Object> cardItem = new LinkedHashMap<>(publishBody);
            cardItem.remove("uniqueCode"); cardItem.remove("sourceId"); cardItem.remove("bizcode");
            cardItem.put("publishScene", "mainPublish");
            cardBody.put("itemInfoJson", mapper.writeValueAsString(cardItem));
            Map<String, Object> cardParam = new LinkedHashMap<>();
            cardParam.put("multiSkuEditingMode", String.valueOf(hasSpecs(itemData)));
            cardParam.put("settingsPreferences", null);
            cardParam.put("supportDefaultOpen", true);
            cardBody.put("param", mapper.writeValueAsString(cardParam));
            JsonNode cards = callMtop(client, jar, "mtop.idle.item.publish.service.cards.list", "1.0", cardBody);
            checkResponse(cards, "cards");

            JsonNode result;
            try {
                result = callMtop(client, jar, "mtop.idle.pc.idleitem.publish", "1.0", publishBody);
            } catch (IOException e) {
                if (publishLog != null) publishLogService.updateLog(publishLog.getId(), "failed", null, null,
                        "最终发布响应不明确，请人工检查商品列表", null);
                return Attempt.unknown("PUBLISH_STATUS_UNKNOWN", "最终发布响应不明确，请人工检查商品列表", jar.getCookieString());
            }
            checkResponse(result, "publish");
            String itemId = findText(result.path("data"), "itemId");
            if (itemId.isBlank()) return Attempt.unknown("PUBLISH_STATUS_UNKNOWN", "发布接口成功但未返回itemId", jar.getCookieString());
            String itemUrl = "https://www.goofish.com/item?id=" + itemId;
            publishLogService.updateLog(publishLog.getId(), "success", itemUrl, itemId, null, null);
            return Attempt.success(itemUrl, itemId, jar.getCookieString());
        } catch (CaptchaException e) {
            log.warn("API发布触发验证，准备浏览器兜底: accountId={}, stage={}", accountId, e.stage);
            if (publishLog != null) publishLogService.updateLog(publishLog.getId(), "failed", null, null,
                    "API触发安全验证，已切换浏览器发布", null);
            return Attempt.fallback(e.code, e.getMessage(), e.stage, jar.getCookieString());
        } catch (PublishException e) {
            if (publishLog != null) publishLogService.updateLog(publishLog.getId(), "failed", null, null, e.getMessage(), null);
            return Attempt.failed(e.code, e.getMessage(), jar.getCookieString());
        } catch (Exception e) {
            log.error("API发布异常: accountId={}", accountId, e);
            if (publishLog != null) publishLogService.updateLog(publishLog.getId(), "failed", null, null, e.getMessage(), null);
            return Attempt.failed("API_PUBLISH_FAILED", e.getMessage(), jar.getCookieString());
        } finally {
            String latest = jar.getCookieString();
            if (!latest.isBlank() && !latest.equals(initialCookie)) accountService.updateCookie(accountId, latest);
            lock.unlock();
        }
    }

    private JsonNode callMtop(OkHttpClient client, SessionCookieJar jar, String api, String version,
                               Map<String, Object> data) throws IOException {
        String json = mapper.writeValueAsString(data);
        String t = String.valueOf(System.currentTimeMillis());
        String token = jar.getMh5tkToken();
        if (token.isBlank()) throw new PublishException("COOKIE_EXPIRED", "Cookie中缺少_m_h5_tk");
        String sign = XianyuSignUtils.generateSign(t, token, json);
        String logId = Long.toString(System.nanoTime(), 36);
        HttpUrl url = Objects.requireNonNull(HttpUrl.parse(MTOP_HOST + api + "/" + version + "/")).newBuilder()
                .addQueryParameter("jsv", "2.7.2").addQueryParameter("appKey", APP_KEY)
                .addQueryParameter("t", t).addQueryParameter("sign", sign).addQueryParameter("v", version)
                .addQueryParameter("type", "originaljson").addQueryParameter("accountSite", "xianyu")
                .addQueryParameter("dataType", "json").addQueryParameter("timeout", "20000")
                .addQueryParameter("api", api).addQueryParameter("sessionOption", "AutoLoginOnly")
                .addQueryParameter("spm_cnt", "a21ybx.publish.0.0").addQueryParameter("log_id", logId).build();
        Request request = new Request.Builder().url(url)
                .header("Origin", "https://www.goofish.com").header("Referer", "https://www.goofish.com/")
                .header("User-Agent", browserUserAgent()).header("Accept", "application/json")
                .post(new FormBody.Builder().add("data", json).build()).build();
        try (Response response = client.newCall(request).execute()) {
            String body = response.body() == null ? "" : response.body().string();
            if (looksLikeCaptcha(body, response.request().url().toString())) throw new CaptchaException("CAPTCHA_REQUIRED", "闲鱼要求安全验证", api);
            if (!response.isSuccessful()) throw new PublishException("HTTP_" + response.code(), "闲鱼接口HTTP错误：" + response.code());
            try {
                return mapper.readTree(body);
            } catch (Exception e) {
                log.error("解析MTOP JSON响应失败. api={}, body={}", api, body, e);
                throw new PublishException("PARSE_ERROR", "解析闲鱼接口响应失败，可能被风控或重定向，返回内容：" + 
                        (body.length() > 500 ? body.substring(0, 500) + "..." : body));
            }
        }
    }

    private List<ImageData> prepareImages(Object raw, OkHttpClient client, SessionCookieJar jar) throws IOException {
        if (!(raw instanceof List<?> list) || list.isEmpty()) throw new PublishException("VALIDATION_ERROR", "商品图片不能为空");
        List<ImageData> result = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) result.add(uploadImage(text(list.get(i)), i == 0, client, jar));
        return result;
    }

    private ImageData uploadImage(String source, boolean major, OkHttpClient client, SessionCookieJar jar) throws IOException {
        byte[] bytes;
        String fileName = "image.jpg";
        if (source.startsWith("file:")) {
            Path path = Path.of(URI.create(source));
            bytes = Files.readAllBytes(path); fileName = path.getFileName().toString();
        } else if (source.startsWith("uploads/") || source.startsWith("/uploads/")) {
            String relative = source.startsWith("/") ? source.substring(1) : source;
            Path root = Path.of(publishImageUploadDir).toAbsolutePath().normalize();
            Path path = Path.of(relative).toAbsolutePath().normalize();
            if (!path.startsWith(root)) throw new PublishException("IMAGE_FAILED", "规格图片不在发布目录内");
            bytes = Files.readAllBytes(path); fileName = path.getFileName().toString();
        } else {
            Request req = new Request.Builder().url(source).header("User-Agent", browserUserAgent()).build();
            try (Response resp = client.newCall(req).execute()) {
                if (!resp.isSuccessful() || resp.body() == null) throw new PublishException("IMAGE_FAILED", "图片下载失败：" + source);
                bytes = resp.body().bytes();
            }
        }
        if (bytes.length == 0 || bytes.length > MAX_IMAGE_BYTES) throw new PublishException("IMAGE_FAILED", "图片为空或超过10MB");
        BufferedImage image = ImageIO.read(new java.io.ByteArrayInputStream(bytes));
        if (image == null) throw new PublishException("IMAGE_FAILED", "无法识别图片格式");
        String uploadedUrl = source;
        if (!source.startsWith("https://img.alicdn.com/")) {
            RequestBody file = RequestBody.create(bytes, IMAGE_JPEG);
            MultipartBody body = new MultipartBody.Builder().setType(MultipartBody.FORM)
                    .addFormDataPart(uploadField, fileName, file).build();
            Request request = new Request.Builder().url(UPLOAD_URL).header("X-Requested-With", "XMLHttpRequest")
                    .header("Origin", "https://www.goofish.com").header("Referer", "https://www.goofish.com/")
                    .header("User-Agent", browserUserAgent())
                    .header("Cookie", jar.getCookieString())
                    .post(body).build();
            
            if (log.isInfoEnabled()) {
                List<Cookie> cookiesSent = jar.loadForRequest(Objects.requireNonNull(HttpUrl.parse(UPLOAD_URL)));
                log.info("图片上传发送请求的 Cookie 数量: {}, 携带的 Key 列表: {}", 
                        cookiesSent.size(), cookiesSent.stream().map(Cookie::name).toList());
            }

            OkHttpClient cleanClient = new OkHttpClient.Builder()
                    .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                    .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                    .build();
            try (Response response = cleanClient.newCall(request).execute()) {
                String responseBody = response.body() == null ? "" : response.body().string();
                if (looksLikeCaptcha(responseBody, response.request().url().toString())) throw new CaptchaException("CAPTCHA_REQUIRED", "图片上传要求安全验证", "upload");
                if (!response.isSuccessful()) throw new PublishException("IMAGE_FAILED", "图片上传失败：HTTP " + response.code());
                try {
                    JsonNode json = mapper.readTree(responseBody);
                    uploadedUrl = findImageUrl(json);
                    if (uploadedUrl.isBlank()) throw new PublishException("IMAGE_FAILED", "图片上传响应中没有图片地址");
                } catch (Exception e) {
                    log.error("解析图片上传响应失败. body={}", responseBody, e);
                    throw new PublishException("IMAGE_FAILED", "解析图片上传响应失败，可能被风控或重定向，返回内容：" + 
                            (responseBody.length() > 500 ? responseBody.substring(0, 500) + "..." : responseBody));
                }
            }
        }
        return new ImageData(uploadedUrl, image.getWidth(), image.getHeight(), major);
    }

    private Map<String, Object> recommendBody(Map<String, Object> itemData, List<ImageData> images) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", text(itemData.get("title"))); body.put("description", text(itemData.get("description")));
        body.put("lockCpv", false); body.put("multiSKU", hasSpecs(itemData));
        body.put("publishScene", "mainPublish"); body.put("scene", "newPublishChoice");
        body.put("imageInfos", images.stream().map(ImageData::asMap).toList()); body.put("uniqueCode", uniqueCode());
        return body;
    }

    private Map<String, Object> buildPublishBody(Map<String, Object> itemData, List<ImageData> images, JsonNode category,
                                                  List<Map<String, Object>> labels, Map<String, Object> address,
                                                  OkHttpClient client, SessionCookieJar jar) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("freebies", false); body.put("itemTypeStr", "b"); body.put("quantity", "1"); body.put("simpleItem", "true");
        body.put("imageInfoDOList", images.stream().map(ImageData::asMap).toList());
        body.put("itemTextDTO", Map.of("desc", text(itemData.get("description")), "title", text(itemData.get("title")), "titleDescSeparate", false));
        body.put("itemLabelExtList", labels);
        if (hasSpecs(itemData)) addSkuData(body, itemData, client, jar);
        else {
            Map<String, Object> price = new LinkedHashMap<>(); price.put("priceInCent", cents(itemData.get("price")));
            if (number(itemData.get("originalPrice")) > 0) price.put("origPriceInCent", cents(itemData.get("originalPrice")));
            body.put("itemPriceDTO", price);
        }
        body.put("userRightsProtocols", List.of(
                Map.of("enable", false, "serviceCode", "FAST_DELIVERY_48_HOUR"),
                Map.of("enable", true, "serviceCode", "FAST_DELIVERY_24_HOUR")));
        body.put("itemPostFeeDTO", Map.of("canFreeShipping", true, "supportFreight", true, "onlyTakeSelf", false));
        body.put("itemAddrDTO", address); body.put("defaultPrice", false);
        Map<String, Object> cat = new LinkedHashMap<>();
        for (String key : List.of("catId", "catName", "channelCatId", "leafId", "tbCatId")) {
            String value = category.path(key).asText(""); if (!value.isBlank()) cat.put(key, value);
        }
        body.put("itemCatDTO", cat); body.put("uniqueCode", uniqueCode());
        body.put("sourceId", "pcMainPublish"); body.put("bizcode", "pcMainPublish"); body.put("publishScene", "pcMainPublish");
        return body;
    }

    @SuppressWarnings("unchecked")
    private void addSkuData(Map<String, Object> body, Map<String, Object> itemData, OkHttpClient client, SessionCookieJar jar) throws IOException {
        List<Map<String, Object>> groups = ((List<?>) itemData.get("specGroups")).stream().filter(Map.class::isInstance)
                .limit(2).map(v -> (Map<String, Object>) v).toList();
        List<Map<String, Object>> properties = new ArrayList<>();
        List<Map<String, Object>> propertyImages = new ArrayList<>();
        List<List<String>> valuesByGroup = new ArrayList<>();
        for (Map<String, Object> group : groups) {
            String name = text(group.get("name"));
            List<String> values = group.get("values") instanceof List<?> valuesRaw ? valuesRaw.stream().map(this::text).filter(v -> !v.isBlank()).toList() : List.of();
            if (name.isBlank() || values.isEmpty()) throw new PublishException("INVALID_SKU", "规格名称和值不能为空");
            valuesByGroup.add(values);
            boolean imageEnabled = Boolean.TRUE.equals(group.get("imageEnabled"));
            List<?> valueImages = group.get("valueImages") instanceof List<?> imgs ? imgs : List.of();
            List<Map<String, Object>> propertyValues = new ArrayList<>();
            for (int i = 0; i < values.size(); i++) {
                Map<String, Object> value = new LinkedHashMap<>(); value.put("propertyValue", values.get(i));
                if (imageEnabled && i < valueImages.size() && valueImages.get(i) != null && !text(valueImages.get(i)).isBlank()) {
                    ImageData image = uploadImage(text(valueImages.get(i)), false, client, jar);
                    value.put("propertyValueImg", image.asMap());
                    propertyImages.add(Map.of("property", Map.of("propertyText", name, "valueText", values.get(i)), "url", image.url));
                }
                propertyValues.add(value);
            }
            properties.add(Map.of("propertyName", name, "supportImage", imageEnabled, "propertyValues", propertyValues));
        }
        List<Map<String, Object>> skus = new ArrayList<>();
        buildSkuCartesian(groups, valuesByGroup, 0, new ArrayList<>(), skus, cents(itemData.get("price")));
        body.put("itemProperties", properties); body.put("itemSkuList", skus); body.put("propertyImageList", propertyImages); body.put("itemPriceDTO", Map.of());
    }

    private void buildSkuCartesian(List<Map<String, Object>> groups, List<List<String>> values, int depth,
                                   List<Map<String, String>> selected, List<Map<String, Object>> output, String price) {
        if (depth == groups.size()) {
            output.add(Map.of("priceInCent", price, "quantity", 1, "propertyList", new ArrayList<>(selected))); return;
        }
        String name = text(groups.get(depth).get("name"));
        for (String value : values.get(depth)) {
            selected.add(Map.of("propertyText", name, "valueText", value));
            buildSkuCartesian(groups, values, depth + 1, selected, output, price); selected.remove(selected.size() - 1);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> resolveAddress(Map<String, Object> itemData, Long accountId) {
        if (itemData.get("addressSnapshot") instanceof Map<?, ?> snapshot) {
            return toItemAddress((Map<String, Object>) snapshot);
        }
        String keyword = text(itemData.get("address"));
        for (XianyuPoiAddressRespDTO dto : publishAddressService.listRemoteAddresses(accountId)) {
            if (keyword.equals(dto.getPoi()) || keyword.equals(dto.getPoiId())) {
                Map<String, Object> address = new LinkedHashMap<>();
                address.put("area", dto.getArea()); address.put("city", dto.getCity()); address.put("prov", dto.getProv());
                address.put("divisionId", dto.getDivisionId()); address.put("gps", dto.getLatitude() + "," + dto.getLongitude());
                address.put("poiId", dto.getPoiId()); address.put("poiName", dto.getPoi()); return address;
            }
        }
        throw new PublishException("ADDRESS_NOT_RESOLVED", "无法解析完整发布地址：" + keyword);
    }

    private Map<String, Object> toItemAddress(Map<String, Object> snapshot) {
        Map<String, Object> address = new LinkedHashMap<>();
        address.put("area", snapshot.get("area"));
        address.put("city", snapshot.get("city"));
        address.put("prov", snapshot.get("prov"));
        address.put("divisionId", snapshot.get("divisionId"));
        String latitude = text(snapshot.get("latitude"));
        String longitude = text(snapshot.get("longitude"));
        address.put("gps", latitude + "," + longitude);
        address.put("poiId", snapshot.get("poiId"));
        address.put("poiName", snapshot.get("poi"));
        if (latitude.isBlank() || longitude.isBlank() || text(snapshot.get("poiId")).isBlank()
                || snapshot.get("divisionId") == null) {
            throw new PublishException("ADDRESS_NOT_RESOLVED", "草稿地址缺少坐标、行政区或POI信息");
        }
        return address;
    }

    private JsonNode selectCategory(JsonNode root, String preferred) {
        List<JsonNode> candidates = new ArrayList<>(); collectCategoryNodes(root, candidates);
        if (!preferred.isBlank()) for (JsonNode n : candidates) if (preferred.equals(n.path("catName").asText()) || preferred.equals(n.path("channelCatName").asText())) return n;
        return candidates.stream().max(Comparator.comparingDouble(n -> n.path("score").asDouble(0))).orElse(null);
    }
    private void collectCategoryNodes(JsonNode node, List<JsonNode> out) {
        if (node.isObject() && node.hasNonNull("catId") && node.hasNonNull("channelCatId") && node.hasNonNull("tbCatId")) out.add(node);
        node.elements().forEachRemaining(child -> collectCategoryNodes(child, out));
    }
    private JsonNode findPropertyValue(JsonNode root, String propertyId, String wanted) {
        if (root.isObject() && propertyId.equals(root.path("propertyId").asText())) {
            JsonNode found = findValue(root, wanted); if (found != null) return found;
        }
        for (JsonNode child : root) { JsonNode found = findPropertyValue(child, propertyId, wanted); if (found != null) return found; }
        return null;
    }
    private JsonNode findValue(JsonNode root, String wanted) {
        if (root.isObject() && (wanted.equalsIgnoreCase(root.path("valueName").asText()) || wanted.equalsIgnoreCase(root.path("label").asText()))) return root;
        for (JsonNode child : root) { JsonNode found = findValue(child, wanted); if (found != null) return found; }
        return null;
    }
    private Map<String, Object> categoryLabel(JsonNode cat) {
        String name = first(cat, "channelCatName", "catName"), channel = cat.path("channelCatId").asText(), tb = cat.path("tbCatId").asText();
        Map<String, Object> label = baseLabel(cat, "-10000", "分类", channel, name); label.put("channelCateName", name); label.put("tbCatId", tb); label.put("valueId", null); label.put("valueName", null); label.put("isUserClick", "0"); return label;
    }
    private Map<String, Object> valueLabel(JsonNode cat, String propertyId, String propertyName, JsonNode value) {
        String valueId = first(value, "valueId", "value"), valueName = first(value, "valueName", "label");
        Map<String, Object> label = baseLabel(cat, propertyId, propertyName, valueId, valueName); label.put("valueId", valueId); label.put("valueName", valueName); label.put("channelCateName", null); label.put("tbCatId", cat.path("tbCatId").asText()); label.put("isUserClick", "1"); return label;
    }
    private Map<String, Object> baseLabel(JsonNode cat, String propertyId, String propertyName, String selectedId, String text) {
        Map<String, Object> label = new LinkedHashMap<>(); label.put("propertyId", propertyId); label.put("propertyName", propertyName);
        label.put("channelCateId", cat.path("channelCatId").asText()); label.put("labelType", "common"); label.put("from", "newPublishChoice");
        label.put("labelFrom", "newPublish"); label.put("text", text); label.put("properties", propertyId + "##" + propertyName + ":" + selectedId + "##" + text); return label;
    }
    private Map<String, Object> brandSearchBody(Map<String, Object> item, JsonNode cat, String brand) {
        return Map.of("inputText", brand, "propertyId", "20000", "description", text(item.get("description")),
                "catId", cat.path("catId").asText(), "channelCatId", cat.path("channelCatId").asText(),
                "tbCatId", cat.path("tbCatId").asText(), "scene", "mainPublish");
    }
    private void checkResponse(JsonNode response, String stage) {
        String ret = response.path("ret").isArray() && !response.path("ret").isEmpty() ? response.path("ret").get(0).asText() : "";
        if (isCaptchaCode(ret)) throw new CaptchaException("CAPTCHA_REQUIRED", ret, stage);
        if (!ret.contains("SUCCESS")) throw new PublishException(stage.equals("badwords") ? "BAD_WORDS" : "MTOP_FAILED", ret.isBlank() ? "闲鱼接口响应异常" : ret);
    }
    private boolean looksLikeCaptcha(String body, String url) {
        String s = (body + " " + url).toLowerCase();
        return s.contains("fail_sys_user_validate") || s.contains("rgv587_error") || s.contains("滑动验证") 
                || s.contains("captcha") || s.contains("_____tmd_____") || s.contains("havana-login") 
                || s.contains("mini-login") || s.contains("<html") || s.contains("<!doctype");
    }
    private boolean isCaptchaCode(String ret) { return ret.contains("FAIL_SYS_USER_VALIDATE") || ret.contains("RGV587_ERROR") || ret.contains("被挤爆啦") || ret.contains("验证"); }
    private String findImageUrl(JsonNode node) { if (node.isTextual() && node.asText().startsWith("https://img.alicdn.com/")) return node.asText(); for (JsonNode child : node) { String found = findImageUrl(child); if (!found.isBlank()) return found; } return ""; }
    private String findText(JsonNode node, String key) { if (node.isObject() && node.hasNonNull(key)) return node.path(key).asText(); for (JsonNode child : node) { String found = findText(child, key); if (!found.isBlank()) return found; } return ""; }
    private String first(JsonNode n, String... keys) { for (String key : keys) { String value = n.path(key).asText(""); if (!value.isBlank()) return value; } return ""; }
    private String cookieValue(SessionCookieJar jar, String key) { return Optional.ofNullable(jar.getCookie(key)).orElse(""); }
    private String uniqueCode() { return System.currentTimeMillis() + String.format("%04d", new Random().nextInt(10000)); }
    private boolean hasSpecs(Map<String, Object> item) { return item.get("specGroups") instanceof List<?> list && !list.isEmpty(); }
    private String cents(Object value) { return String.valueOf(Math.round(number(value) * 100)); }
    private double number(Object value) { if (value instanceof Number n) return n.doubleValue(); try { return Double.parseDouble(text(value)); } catch (Exception ignored) { return 0; } }
    private String text(Object value) { return value == null ? "" : String.valueOf(value).trim(); }
    private String browserUserAgent() { return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36"; }
    private void validate(Map<String, Object> item, String cookie) { if (item == null || text(item.get("title")).isBlank()) throw new PublishException("VALIDATION_ERROR", "标题不能为空"); if (number(item.get("price")) <= 0) throw new PublishException("VALIDATION_ERROR", "价格必须大于0"); if (cookie == null || cookie.isBlank()) throw new PublishException("COOKIE_EXPIRED", "Cookie不能为空"); }

    @Data @AllArgsConstructor private static class ImageData {
        private String url; private int width; private int height; private boolean major;
        Map<String, Object> asMap() { Map<String, Object> m = new LinkedHashMap<>(); m.put("extraInfo", Map.of("isH", "false", "isT", "false", "raw", "false")); m.put("isQrCode", false); m.put("url", url); m.put("heightSize", height); m.put("widthSize", width); m.put("major", major); m.put("type", 0); m.put("status", "done"); return m; }
    }
    private static class PublishException extends RuntimeException { final String code; PublishException(String code, String message) { super(message); this.code = code; } }
    private static class CaptchaException extends PublishException { final String stage; CaptchaException(String code, String message, String stage) { super(code, message); this.stage = stage; } }

    @Data @AllArgsConstructor
    public static class Attempt {
        public enum Status { SUCCESS, FALLBACK, FAILED, UNKNOWN }
        private Status status; private String errorCode; private String message; private String stage; private String itemUrl; private String itemId; private String latestCookie;
        static Attempt success(String url, String id, String cookie) { return new Attempt(Status.SUCCESS, null, "发布成功", "publish", url, id, cookie); }
        static Attempt fallback(String code, String msg, String stage, String cookie) { return new Attempt(Status.FALLBACK, code, msg, stage, null, null, cookie); }
        static Attempt failed(String code, String msg, String cookie) { return new Attempt(Status.FAILED, code, msg, null, null, null, cookie); }
        static Attempt unknown(String code, String msg, String cookie) { return new Attempt(Status.UNKNOWN, code, msg, "publish", null, null, cookie); }
    }
}
