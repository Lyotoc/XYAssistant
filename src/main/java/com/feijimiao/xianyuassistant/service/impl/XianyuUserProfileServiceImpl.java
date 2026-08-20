package com.feijimiao.xianyuassistant.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.feijimiao.xianyuassistant.service.AccountService;
import com.feijimiao.xianyuassistant.service.XianyuMtopClient;
import com.feijimiao.xianyuassistant.service.XianyuUserProfileService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class XianyuUserProfileServiceImpl implements XianyuUserProfileService {
    private static final String API = "mtop.taobao.idlemessage.pc.user.query";

    @Autowired
    private AccountService accountService;

    @Autowired
    private XianyuMtopClient mtopClient;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public Profile fetchPeerProfile(Long accountId, String cid, int sessionType) {
        int userType = userTypeFor(sessionType);
        String cookie = accountService.getCookieByAccountId(accountId);
        if (cookie == null || cookie.isBlank()) {
            throw new IllegalStateException("账号 Cookie 不存在，请重新登录");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sessionId", cid.replace("@goofish", ""));
        data.put("sessionType", sessionType);
        data.put("type", userType);
        data.put("isOwner", false);

        String response = mtopClient.call(API, "4.0", data, cookie);
        if (response == null || response.isBlank()) {
            throw new IllegalStateException("闲鱼用户资料服务网络请求失败");
        }
        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode ret = root.path("ret");
            String firstRet = ret.isArray() && !ret.isEmpty() ? ret.get(0).asText() : "";
            if (!firstRet.startsWith("SUCCESS::")) {
                if (firstRet.contains("SESSION_EXPIRED") || firstRet.contains("TOKEN_EXPIRED")) {
                    throw new IllegalStateException("闲鱼登录已过期，请重新登录后再试");
                }
                throw new IllegalStateException("闲鱼用户资料服务失败: "
                        + (firstRet.isBlank() ? "响应缺少 ret" : firstRet));
            }
            JsonNode userInfo = root.path("data").path("userInfo");
            if (!userInfo.isObject()) {
                throw new IllegalStateException("闲鱼用户资料响应结构异常");
            }
            String name = firstNonBlank(userInfo.path("fishNick").asText(null),
                    userInfo.path("nick").asText(null));
            return new Profile(name, userInfo.path("logo").asText(null));
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("闲鱼用户资料响应 JSON 异常", e);
        }
    }

    private int userTypeFor(int sessionType) {
        return switch (sessionType) {
            case 1 -> 0;
            case 3, 24 -> 10;
            default -> throw new IllegalArgumentException(
                    "消息管理 HAR 未覆盖 sessionType=" + sessionType + " 的用户资料协议");
        };
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }
}
