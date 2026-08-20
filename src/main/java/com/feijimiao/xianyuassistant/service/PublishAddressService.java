package com.feijimiao.xianyuassistant.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.feijimiao.xianyuassistant.entity.PublishAddress;
import com.feijimiao.xianyuassistant.controller.dto.XianyuPoiAddressRespDTO;
import com.feijimiao.xianyuassistant.mapper.PublishAddressMapper;
import com.feijimiao.xianyuassistant.utils.XianyuApiCallUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 发布地址池服务
 */
@Slf4j
@Service
public class PublishAddressService {

    @Autowired
    private PublishAddressMapper publishAddressMapper;

    @Autowired
    private XianyuApiCallUtils xianyuApiCallUtils;

    @Autowired
    private AccountService accountService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final String POI_API = "mtop.taobao.idle.local.poi.get";

    @Value("${xianyu.poi.longitude}")
    private Double poiLongitude;

    @Value("${xianyu.poi.latitude}")
    private Double poiLatitude;

    public List<XianyuPoiAddressRespDTO> listRemoteAddresses(Long accountId) {
        if (accountId == null || accountId <= 0) {
            throw new IllegalArgumentException("账号ID不能为空");
        }
        String cookie = accountService.getCookieByAccountId(accountId);
        if (cookie == null || cookie.isBlank()) {
            throw new IllegalArgumentException("账号Cookie不存在");
        }
        Map<String, Object> configuredLocation = coordinateData(poiLongitude, poiLatitude);
        XianyuApiCallUtils.ApiCallResult result = callPoiApi(accountId, cookie, configuredLocation);
        if (!result.isSuccess()) {
            throw new RuntimeException(result.getErrorMessage());
        }
        try {
            JsonNode data = objectMapper.readTree(result.getResponse()).path("data");
            JsonNode selectedPoi = data.path("selectedPoi");

            if (log.isDebugEnabled()) {
                log.debug("获取地址列表响应数据 => {}", result.getResponse());
            }

            // 前端不申请浏览器定位，首轮使用服务端配置的高精度坐标。配置坐标没有返回
            // 完整列表时，使用 selectedPoi 自带坐标进行最后一次降级补查。
            if (isEmptyAddressList(data.path("commonAddresses"))
                    && isEmptyAddressList(data.path("nearbyAddresses"))
                    && hasCoordinates(selectedPoi)) {
                Map<String, Object> location = coordinateData(
                        selectedPoi.path("longitude").asDouble(),
                        selectedPoi.path("latitude").asDouble());
                log.info("闲鱼POI配置坐标未返回地址列表，使用 selectedPoi 坐标降级补查: accountId={}", accountId);
                XianyuApiCallUtils.ApiCallResult locationResult = callPoiApi(accountId, cookie, location);
                if (locationResult.isSuccess()) {
                    JsonNode locationData = objectMapper.readTree(locationResult.getResponse()).path("data");
                    if (!isEmptyAddressList(locationData.path("commonAddresses"))
                            || !isEmptyAddressList(locationData.path("nearbyAddresses"))) {
                        data = locationData;
                    } else {
                        log.warn("闲鱼POI坐标补查仍未返回地址列表: accountId={}, dataFields={}",
                                accountId, fieldNames(locationData));
                    }
                } else {
                    log.warn("闲鱼POI坐标补查失败，保留首轮当前地址: accountId={}, error={}",
                            accountId, locationResult.getErrorMessage());
                }
            }
            LinkedHashMap<String, XianyuPoiAddressRespDTO> unique = new LinkedHashMap<>();
            JsonNode resolvedSelectedPoi = data.path("selectedPoi");
            addPoi(unique, resolvedSelectedPoi.isMissingNode() || resolvedSelectedPoi.isNull()
                    ? selectedPoi : resolvedSelectedPoi, "当前选中", true);
            addPoiList(unique, data.path("commonAddresses"), "常用地址");
            addPoiList(unique, data.path("nearbyAddresses"), "附近地址");
            long selectedCount = unique.values().stream().filter(item -> "当前选中".equals(item.getGroup())).count();
            long commonCount = unique.values().stream().filter(item -> "常用地址".equals(item.getGroup())).count();
            long nearbyCount = unique.values().stream().filter(item -> "附近地址".equals(item.getGroup())).count();
            log.info("闲鱼发布地址解析完成: accountId={}, 当前选中={}, 常用地址={}, 附近地址={}",
                    accountId, selectedCount, commonCount, nearbyCount);
            if (unique.isEmpty()) {
                log.warn("闲鱼POI接口返回成功但地址为空，使用本地发布地址池: accountId={}, dataFields={}",
                        accountId, data.fieldNames().hasNext() ? data.toString() : "[]");
                return listLocalAddressFallback(accountId);
            }
            return new ArrayList<>(unique.values());
        } catch (Exception e) {
            throw new RuntimeException("闲鱼地址响应解析失败", e);
        }
    }

    private XianyuApiCallUtils.ApiCallResult callPoiApi(Long accountId, String cookie,
                                                         Map<String, Object> data) {
        String logId = Long.toString(System.currentTimeMillis(), 36);
        log.info("调用闲鱼POI接口: accountId={}, data={}", accountId, data);
        return xianyuApiCallUtils.callApiWithRetry(
                accountId, POI_API, data, cookie,
                Map.of(
                        "Origin", "https://www.goofish.com",
                        "Referer", "https://www.goofish.com/",
                        "EagleEye-UserData", "spm-cnt=a21ybx",
                        "Priority", "u=1, i",
                        "User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Safari/537.36 Edg/149.0.0.0",
                        "Sec-Ch-Ua", "\"Microsoft Edge\";v=\"149\", \"Chromium\";v=\"149\", \"Not)A;Brand\";v=\"24\"",
                        "Sec-Ch-Ua-Mobile", "?0",
                        "Sec-Ch-Ua-Platform", "\"Windows\""),
                Map.of(
                        "spm_cnt", "a21ybx.publish.0.0",
                        "spm_pre", "a21ybx.changelog.0.0." + logId,
                        "log_id", logId));
    }

    private boolean isEmptyAddressList(JsonNode node) {
        return !node.isArray() || node.isEmpty();
    }

    private boolean hasCoordinates(JsonNode poi) {
        return poi != null
                && !poi.path("longitude").asText().isBlank()
                && !poi.path("latitude").asText().isBlank();
    }

    private Map<String, Object> coordinateData(Double longitude, Double latitude) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("longitude", longitude);
        data.put("latitude", latitude);
        return data;
    }

    private List<String> fieldNames(JsonNode node) {
        List<String> names = new ArrayList<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private List<XianyuPoiAddressRespDTO> listLocalAddressFallback(Long accountId) {
        List<PublishAddress> rows = publishAddressMapper.selectList(
                new LambdaQueryWrapper<PublishAddress>()
                        .eq(PublishAddress::getIsEnabled, true)
                        .and(q -> q.eq(PublishAddress::getAccountId, accountId)
                                .or().isNull(PublishAddress::getAccountId))
                        .orderByAsc(PublishAddress::getSortOrder));
        List<XianyuPoiAddressRespDTO> result = new ArrayList<>();
        for (PublishAddress row : rows) {
            String keyword = row.getSearchKeyword() != null && !row.getSearchKeyword().isBlank()
                    ? row.getSearchKeyword() : row.getName();
            if (keyword == null || keyword.isBlank()) continue;
            XianyuPoiAddressRespDTO dto = new XianyuPoiAddressRespDTO();
            dto.setGroup("地址池");
            dto.setPoi(row.getName() != null && !row.getName().isBlank() ? row.getName() : keyword);
            dto.setAddress(keyword);
            dto.setPoiId("local-" + row.getId());
            result.add(dto);
        }
        if (result.isEmpty()) {
            XianyuPoiAddressRespDTO dto = new XianyuPoiAddressRespDTO();
            dto.setGroup("默认地址");
            dto.setPoi(defaultAddress);
            dto.setAddress(defaultAddress);
            dto.setPoiId("local-default");
            result.add(dto);
        }
        return result;
    }

    private void addPoiList(Map<String, XianyuPoiAddressRespDTO> target, JsonNode list, String group) {
        if (!list.isArray()) return;
        for (JsonNode node : list) addPoi(target, node, group, false);
    }

    private void addPoi(Map<String, XianyuPoiAddressRespDTO> target, JsonNode node,
                        String group, boolean selected) {
        if (node == null || node.isMissingNode() || node.isNull()) return;
        XianyuPoiAddressRespDTO dto = objectMapper.convertValue(node, XianyuPoiAddressRespDTO.class);
        dto.setGroup(group);
        dto.setSelected(selected);
        String poiKey = dto.getPoiId() != null && !dto.getPoiId().isBlank()
                ? dto.getPoiId() : dto.getPoi() + "|" + dto.getAddress();
        // 同一 POI 可以同时是当前选择和常用地址；按分组去重才能完整复刻闲鱼列表。
        String key = group + "|" + poiKey;
        XianyuPoiAddressRespDTO existing = target.get(key);
        if (existing == null || selected) target.put(key, dto);
    }

    @Value("${playwright.address.default:南京}")
    private String defaultAddress;

    private static final DateTimeFormatter DATETIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private String getCurrentTimeString() {
        return LocalDateTime.now().format(DATETIME_FORMATTER);
    }

    /**
     * 创建地址
     */
    public PublishAddress createAddress(PublishAddress address) {
        address.setUseCount(0);
        address.setCreatedTime(getCurrentTimeString());
        address.setUpdatedTime(getCurrentTimeString());
        publishAddressMapper.insert(address);
        log.info("创建发布地址: id={}, name={}", address.getId(), address.getName());
        return address;
    }

    /**
     * 更新地址
     */
    public PublishAddress updateAddress(Long id, PublishAddress address) {
        PublishAddress existing = publishAddressMapper.selectById(id);
        if (existing == null) {
            throw new RuntimeException("地址不存在: id=" + id);
        }

        if (address.getName() != null) {
            existing.setName(address.getName());
        }
        if (address.getSearchKeyword() != null) {
            existing.setSearchKeyword(address.getSearchKeyword());
        }
        if (address.getAccountId() != null) {
            existing.setAccountId(address.getAccountId());
        }
        if (address.getWeight() != null) {
            existing.setWeight(address.getWeight());
        }
        if (address.getSortOrder() != null) {
            existing.setSortOrder(address.getSortOrder());
        }
        if (address.getIsEnabled() != null) {
            existing.setIsEnabled(address.getIsEnabled());
        }
        if (address.getRemark() != null) {
            existing.setRemark(address.getRemark());
        }
        existing.setUpdatedTime(getCurrentTimeString());

        publishAddressMapper.updateById(existing);
        log.info("更新发布地址: id={}", id);
        return existing;
    }

    /**
     * 分页查询地址
     */
    public IPage<PublishAddress> listAddresses(String keyword, int page, int pageSize) {
        LambdaQueryWrapper<PublishAddress> queryWrapper = new LambdaQueryWrapper<>();

        if (keyword != null && !keyword.isEmpty()) {
            queryWrapper.and(wrapper -> wrapper
                    .like(PublishAddress::getName, keyword)
                    .or()
                    .like(PublishAddress::getSearchKeyword, keyword)
                    .or()
                    .like(PublishAddress::getRemark, keyword));
        }

        queryWrapper.orderByAsc(PublishAddress::getSortOrder)
                .orderByDesc(PublishAddress::getCreatedTime);

        Page<PublishAddress> pageParam = new Page<>(page, pageSize);
        return publishAddressMapper.selectPage(pageParam, queryWrapper);
    }

    /**
     * 批量删除地址
     */
    public void batchDelete(List<Long> ids) {
        if (ids != null && !ids.isEmpty()) {
            publishAddressMapper.deleteBatchIds(ids);
            log.info("批量删除发布地址: ids={}", ids);
        }
    }

    /**
     * 更新地址启用状态
     */
    public void updateStatus(Long id, boolean enabled) {
        PublishAddress address = publishAddressMapper.selectById(id);
        if (address == null) {
            throw new RuntimeException("地址不存在: id=" + id);
        }

        address.setIsEnabled(enabled);
        address.setUpdatedTime(getCurrentTimeString());
        publishAddressMapper.updateById(address);
        log.info("更新发布地址状态: id={}, enabled={}", id, enabled);
    }

    /**
     * 解析发布地址（优先级：账号专属 → 全局池 → 默认值）
     */
    public String resolveAddress(Long accountId) {
        // 1. 查账号专属地址
        List<PublishAddress> accountAddresses = publishAddressMapper.selectList(
                new LambdaQueryWrapper<PublishAddress>()
                        .eq(PublishAddress::getAccountId, accountId)
                        .eq(PublishAddress::getIsEnabled, true)
                        .orderByDesc(PublishAddress::getWeight)
                        .orderByAsc(PublishAddress::getSortOrder));
        if (!accountAddresses.isEmpty()) {
            return selectByWeight(accountAddresses);
        }

        // 2. 查全局地址池
        List<PublishAddress> globalAddresses = publishAddressMapper.selectList(
                new LambdaQueryWrapper<PublishAddress>()
                        .isNull(PublishAddress::getAccountId)
                        .eq(PublishAddress::getIsEnabled, true)
                        .orderByDesc(PublishAddress::getWeight)
                        .orderByAsc(PublishAddress::getSortOrder));
        if (!globalAddresses.isEmpty()) {
            return selectByWeight(globalAddresses);
        }

        // 3. 返回默认值
        log.info("地址池为空，使用默认地址: {}", defaultAddress);
        return defaultAddress;
    }

    /**
     * 加权随机选择
     */
    private String selectByWeight(List<PublishAddress> addresses) {
        if (addresses.size() == 1) {
            updateUsage(addresses.get(0));
            return addresses.get(0).getSearchKeyword();
        }

        int totalWeight = addresses.stream().mapToInt(a -> a.getWeight() != null ? a.getWeight() : 1).sum();
        int random = ThreadLocalRandom.current().nextInt(totalWeight);
        int cumulative = 0;

        for (PublishAddress addr : addresses) {
            cumulative += (addr.getWeight() != null ? addr.getWeight() : 1);
            if (random < cumulative) {
                updateUsage(addr);
                return addr.getSearchKeyword();
            }
        }

        // 兜底
        updateUsage(addresses.get(0));
        return addresses.get(0).getSearchKeyword();
    }

    /**
     * 更新使用次数和时间
     */
    private void updateUsage(PublishAddress address) {
        address.setUseCount((address.getUseCount() != null ? address.getUseCount() : 0) + 1);
        address.setLastUsedAt(getCurrentTimeString());
        publishAddressMapper.updateById(address);
    }
}
