package com.feijimiao.xianyuassistant.entity;

import lombok.Data;

/**
 * 闲鱼远端会话的本地缓存。cid 是会话标识，不能与单条消息的 pnmId/messageId 混用。
 */
@Data
public class XianyuChatConversation {
    private Long id;
    private Long xianyuAccountId;
    private String cid;
    private Integer sessionType;
    private String peerUserId;
    private String peerUserName;
    private String peerAvatar;
    private String xyGoodsId;
    private String goodsTitle;
    private String goodsImage;
    private String lastMessageId;
    private String lastMessage;
    private Integer lastContentType;
    private Long lastMessageTime;
    private Integer unreadCount;
    private Long topRank;
    private Boolean visible;
    private Long remoteCursor;
    private Long syncedAt;
}
