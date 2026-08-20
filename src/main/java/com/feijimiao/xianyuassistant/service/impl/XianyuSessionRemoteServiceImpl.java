package com.feijimiao.xianyuassistant.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.feijimiao.xianyuassistant.controller.dto.ChatMessageDTO;
import com.feijimiao.xianyuassistant.controller.dto.ConversationDTO;
import com.feijimiao.xianyuassistant.entity.XianyuChatMessage;
import com.feijimiao.xianyuassistant.service.WebSocketService;
import com.feijimiao.xianyuassistant.service.XianyuSessionRemoteService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 基于网页 HAR 中 LWP 路由实现的会话同步，不猜测未抓到的写接口。
 */
@Slf4j
@Service
public class XianyuSessionRemoteServiceImpl implements XianyuSessionRemoteService {
    static final long FIRST_CURSOR = 9_007_199_254_740_991L;
    private static final String LIST_CONVERSATIONS = "/r/Conversation/listNewestPagination";
    private static final String LIST_MESSAGES = "/r/MessageManager/listUserMessages";
    private static final String CLEAR_RED_POINT = "/r/Conversation/clearRedPoint";
    private static final String READ_MESSAGES = "/r/MessageStatus/read";

    @Autowired
    private WebSocketService webSocketService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public ConversationPage fetchConversations(Long accountId, String accountUserId,
                                                Long cursor, int pageSize) {
        long requestCursor = cursor == null ? FIRST_CURSOR : cursor;
        Map<String, Object> body = requireBody(webSocketService.request(
                accountId, LIST_CONVERSATIONS, List.of(requestCursor, pageSize)));
        List<?> rawConversations = list(body.get("userConvs"), "userConvs");
        List<ConversationDTO> conversations = new ArrayList<>();
        for (Object raw : rawConversations) {
            Map<String, Object> wrapper = map(raw, "userConvs[]");
            Map<String, Object> userConversation = optionalMap(wrapper.get("singleChatUserConversation"));
            if (userConversation == null) {
                continue;
            }
            conversations.add(parseConversation(accountId, accountUserId, userConversation));
        }
        return new ConversationPage(conversations, longValue(body.get("nextCursor"), requestCursor),
                booleanValue(body.get("hasMore")));
    }

    @Override
    public MessagePage fetchMessages(Long accountId, String accountUserId, String cid,
                                     Long cursor, int pageSize) {
        long requestCursor = cursor == null ? FIRST_CURSOR : cursor;
        Map<String, Object> body = requireBody(webSocketService.request(
                accountId, LIST_MESSAGES, List.of(cid, false, requestCursor, pageSize, false)));
        Object rawMessageModels = body.get("userMessageModels");
        if (!(rawMessageModels instanceof List<?> rawMessages)) {
            return new MessagePage(List.of(), List.of(), requestCursor, false, false,
                    "闲鱼未对该会话提供普通聊天历史");
        }
        Map<String, ParsedMessage> deduplicated = new LinkedHashMap<>();
        for (Object raw : rawMessages) {
            Map<String, Object> model = map(raw, "userMessageModels[]");
            ParsedMessage parsed = parseMessage(accountId, accountUserId, cid, model);
            if (parsed != null) {
                deduplicated.putIfAbsent(parsed.dto.getPnmId(), parsed);
            }
        }
        List<ParsedMessage> parsedMessages = new ArrayList<>(deduplicated.values());
        parsedMessages.sort(Comparator.comparingLong(value ->
                value.dto.getMessageTime() == null ? 0L : value.dto.getMessageTime()));
        return new MessagePage(
                parsedMessages.stream().map(value -> value.dto).toList(),
                parsedMessages.stream().map(value -> value.entity).toList(),
                longValue(body.get("nextCursor"), requestCursor),
                booleanValue(body.get("hasMore")),
                true,
                null);
    }

    @Override
    public void markRead(Long accountId, String cid, String lastMessageId) {
        Map<String, Object> clearItem = new LinkedHashMap<>();
        clearItem.put("cid", cid);
        clearItem.put("messageId", lastMessageId);
        requireSuccess(webSocketService.request(accountId, CLEAR_RED_POINT,
                List.of(List.of(clearItem))), false);
        requireSuccess(webSocketService.request(accountId, READ_MESSAGES,
                List.of(List.of(lastMessageId))), false);
    }

    private ConversationDTO parseConversation(Long accountId, String accountUserId,
                                              Map<String, Object> userConversation) {
        Map<String, Object> conversation = map(userConversation.get("singleChatConversation"),
                "singleChatConversation");
        String cid = requiredString(conversation.get("cid"), "cid");
        Map<String, Object> extension = optionalMap(conversation.get("extension"));
        if (extension == null) {
            extension = Map.of();
        }
        String pairFirst = cleanUserId(stringValue(conversation.get("pairFirst")));
        String pairSecond = cleanUserId(stringValue(conversation.get("pairSecond")));
        String owner = cleanUserId(accountUserId);
        String peerUserId = Objects.equals(owner, pairFirst) ? pairSecond : pairFirst;
        if (peerUserId == null || Objects.equals(owner, peerUserId)) {
            peerUserId = cleanUserId(stringValue(extension.get("extUserId")));
        }

        Map<String, Object> lastModel = optionalMap(userConversation.get("lastMessage"));
        Map<String, Object> lastMessage = lastModel == null ? null : optionalMap(lastModel.get("message"));
        ConversationDTO dto = new ConversationDTO();
        dto.setCid(cid);
        dto.setPnmId(cid); // 旧客户端兼容；新代码使用 cid。
        dto.setSId(cid);
        dto.setAccountId(accountId);
        dto.setBuyerUserId(peerUserId);
        dto.setSessionType(integerValue(conversation.get("bizType"), 1));
        dto.setXyGoodsId(stringValue(extension.get("itemId")));
        dto.setGoodsTitle(stringValue(extension.get("itemTitle")));
        dto.setUnreadCount(integerValue(userConversation.get("redPoint"), 0));
        dto.setPinned(longValue(userConversation.get("topRank"), 0L) > 0L);
        dto.setVisible(integerValue(userConversation.get("visible"), 1) != 0);
        dto.setTotalCount(0);
        dto.setBuyerUserName(stringValue(extension.get("squadName_" + peerUserId)));

        if (lastMessage != null) {
            dto.setLastMessageId(stringValue(lastMessage.get("messageId")));
            dto.setLastMessageTime(longValue(lastMessage.get("createAt"), 0L));
            MessageContent content = parseContent(lastMessage);
            dto.setLastContentType(content.type);
            dto.setLastMessage(content.value);
            Map<String, Object> lastExtension = optionalMap(lastMessage.get("extension"));
            if ((dto.getBuyerUserName() == null || dto.getBuyerUserName().isBlank())
                    && lastExtension != null
                    && Objects.equals(peerUserId, cleanUserId(stringValue(lastExtension.get("senderUserId"))))) {
                dto.setBuyerUserName(stringValue(lastExtension.get("reminderTitle")));
            }
        }
        return dto;
    }

    private ParsedMessage parseMessage(Long accountId, String accountUserId, String expectedCid,
                                       Map<String, Object> model) {
        Map<String, Object> message = map(model.get("message"), "message");
        String messageId = requiredString(message.get("messageId"), "messageId");
        String cid = requiredString(message.get("cid"), "message.cid");
        if (!Objects.equals(cleanCid(expectedCid), cleanCid(cid))) {
            throw new IllegalStateException("闲鱼返回了不属于请求会话的消息");
        }
        Map<String, Object> sender = optionalMap(message.get("sender"));
        Map<String, Object> extension = optionalMap(message.get("extension"));
        String senderUserId = cleanUserId(sender == null ? null : stringValue(sender.get("uid")));
        if (senderUserId == null && extension != null) {
            senderUserId = cleanUserId(stringValue(extension.get("senderUserId")));
        }
        MessageContent content = parseContent(message);
        long messageTime = longValue(message.get("createAt"), 0L);
        String senderName = extension == null ? null : stringValue(extension.get("reminderTitle"));
        String reminderUrl = extension == null ? null : stringValue(extension.get("reminderUrl"));

        ChatMessageDTO dto = new ChatMessageDTO();
        dto.setPnmId(messageId);
        dto.setSId(cid);
        dto.setAccountId(accountId);
        dto.setContentType(content.type);
        dto.setMsgContent(content.value);
        dto.setSenderUserId(senderUserId);
        dto.setSenderUserName(senderName);
        dto.setIsSelf(Objects.equals(cleanUserId(accountUserId), senderUserId));
        dto.setReminderUrl(reminderUrl);
        dto.setXyGoodsId(itemIdFromUrl(reminderUrl));
        dto.setMessageTime(messageTime);

        XianyuChatMessage entity = new XianyuChatMessage();
        entity.setXianyuAccountId(accountId);
        entity.setLwp(LIST_MESSAGES);
        entity.setPnmId(messageId);
        entity.setSId(cid);
        entity.setContentType(content.type);
        entity.setMsgContent(content.value);
        entity.setSenderUserId(senderUserId);
        entity.setSenderUserName(senderName);
        entity.setReminderUrl(reminderUrl);
        entity.setXyGoodsId(dto.getXyGoodsId());
        entity.setMessageSource(XianyuChatMessage.SOURCE_REMOTE_HISTORY);
        entity.setMessageTime(messageTime);
        try {
            entity.setCompleteMsg(objectMapper.writeValueAsString(message));
        } catch (Exception e) {
            throw new IllegalStateException("闲鱼历史消息 JSON 序列化失败", e);
        }
        return new ParsedMessage(dto, entity);
    }

    private MessageContent parseContent(Map<String, Object> message) {
        Map<String, Object> content = optionalMap(message.get("content"));
        if (content == null) {
            return new MessageContent(0, "");
        }
        Map<String, Object> custom = optionalMap(content.get("custom"));
        if (custom != null) {
            String encoded = stringValue(custom.get("data"));
            if (encoded != null && !encoded.isBlank()) {
                try {
                    byte[] decoded = Base64.getDecoder().decode(encoded);
                    Map<String, Object> value = objectMapper.readValue(decoded,
                            new TypeReference<Map<String, Object>>() {});
                    int type = integerValue(value.get("contentType"), 0);
                    Map<String, Object> text = optionalMap(value.get("text"));
                    if (text != null) {
                        return new MessageContent(type == 0 ? 1 : type,
                                stringValue(text.get("text")));
                    }
                    Map<String, Object> image = optionalMap(value.get("image"));
                    if (image != null) {
                        List<?> pics = list(image.get("pics"), "image.pics");
                        Map<String, Object> first = pics.isEmpty() ? null : map(pics.get(0), "image.pics[]");
                        return new MessageContent(type == 0 ? 2 : type,
                                first == null ? "" : objectMapper.writeValueAsString(first));
                    }
                    Map<String, Object> tip = optionalMap(value.get("tip"));
                    if (tip != null) {
                        return new MessageContent(type == 0 ? 32 : type, stringValue(tip.get("tip")));
                    }
                    return new MessageContent(type, firstNonBlank(
                            stringValue(custom.get("summary")), stringValue(custom.get("title")), "[卡片消息]"));
                } catch (IllegalArgumentException e) {
                    throw new IllegalStateException("闲鱼消息内容 Base64 异常", e);
                } catch (Exception e) {
                    throw new IllegalStateException("闲鱼消息内容 JSON 异常", e);
                }
            }
            return new MessageContent(integerValue(custom.get("type"), 0),
                    firstNonBlank(stringValue(custom.get("summary")), stringValue(custom.get("title")), ""));
        }
        Map<String, Object> text = optionalMap(content.get("text"));
        if (text != null) {
            return new MessageContent(1, firstNonBlank(
                    stringValue(text.get("content")), stringValue(text.get("text")), ""));
        }
        return new MessageContent(integerValue(content.get("contentType"), 0), "");
    }

    private Map<String, Object> requireBody(Map<String, Object> envelope) {
        requireSuccess(envelope, true);
        return map(envelope.get("body"), "body");
    }

    private void requireSuccess(Map<String, Object> envelope, boolean bodyRequired) {
        if (envelope == null) {
            throw new IllegalStateException("闲鱼会话服务返回空响应");
        }
        int code = integerValue(envelope.get("code"), -1);
        if (code == 401) {
            throw new IllegalStateException("闲鱼登录已过期，请重新登录后再试");
        }
        if (code != 200) {
            String message = firstNonBlank(stringValue(envelope.get("message")),
                    stringValue(envelope.get("msg")), "未知错误");
            throw new IllegalStateException("闲鱼会话服务失败(" + code + "): " + message);
        }
        if (bodyRequired && !(envelope.get("body") instanceof Map)) {
            throw new IllegalStateException("闲鱼会话服务响应结构异常：缺少 body");
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> map(Object value, String field) {
        if (!(value instanceof Map)) {
            throw new IllegalStateException("闲鱼会话服务响应结构异常：" + field);
        }
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> optionalMap(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : null;
    }

    private List<?> list(Object value, String field) {
        if (!(value instanceof List)) {
            throw new IllegalStateException("闲鱼会话服务响应结构异常：" + field);
        }
        return (List<?>) value;
    }

    private String requiredString(Object value, String field) {
        String result = stringValue(value);
        if (result == null || result.isBlank()) {
            throw new IllegalStateException("闲鱼会话服务响应结构异常：" + field);
        }
        return result;
    }

    private String stringValue(Object value) {
        return value == null ? null : value.toString();
    }

    private int integerValue(Object value, int defaultValue) {
        if (value == null) return defaultValue;
        if (value instanceof Number number) return number.intValue();
        try {
            return Integer.parseInt(value.toString());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private long longValue(Object value, long defaultValue) {
        if (value == null) return defaultValue;
        if (value instanceof Number number) return number.longValue();
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private boolean booleanValue(Object value) {
        if (value instanceof Boolean bool) return bool;
        if (value instanceof Number number) return number.intValue() != 0;
        return Boolean.parseBoolean(stringValue(value));
    }

    private String cleanUserId(String value) {
        return value == null ? null : value.replace("@goofish", "");
    }

    private String cleanCid(String value) {
        return value == null ? null : value.replace("@goofish", "");
    }

    private String itemIdFromUrl(String url) {
        if (url == null) return null;
        java.util.regex.Matcher matcher =
                java.util.regex.Pattern.compile("(?:[?&]|%26)itemId(?:=|%3D)(\\d+)").matcher(url);
        return matcher.find() ? matcher.group(1) : null;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }

    private record MessageContent(int type, String value) {}
    private record ParsedMessage(ChatMessageDTO dto, XianyuChatMessage entity) {}
}
