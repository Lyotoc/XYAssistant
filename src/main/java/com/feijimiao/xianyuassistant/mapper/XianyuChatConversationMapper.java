package com.feijimiao.xianyuassistant.mapper;

import com.feijimiao.xianyuassistant.entity.XianyuChatConversation;
import org.apache.ibatis.annotations.*;

@Mapper
public interface XianyuChatConversationMapper {

    @Delete("DELETE FROM xianyu_chat_conversation WHERE xianyu_account_id=#{accountId}")
    int deleteByAccountId(@Param("accountId") Long accountId);

    @Select("SELECT * FROM xianyu_chat_conversation WHERE xianyu_account_id=#{accountId} AND cid=#{cid}")
    XianyuChatConversation findByAccountIdAndCid(@Param("accountId") Long accountId,
                                                  @Param("cid") String cid);

    @Select("SELECT COUNT(*) FROM xianyu_chat_conversation " +
            "WHERE xianyu_account_id=#{accountId} AND peer_user_id=#{peerUserId}")
    int countByAccountIdAndPeerUserId(@Param("accountId") Long accountId,
                                      @Param("peerUserId") String peerUserId);

    @Insert("INSERT INTO xianyu_chat_conversation (" +
            "xianyu_account_id,cid,session_type,peer_user_id,peer_user_name,peer_avatar," +
            "xy_goods_id,goods_title,goods_image,last_message_id,last_message,last_content_type," +
            "last_message_time,unread_count,top_rank,visible,remote_cursor,synced_at" +
            ") VALUES (" +
            "#{xianyuAccountId},#{cid},#{sessionType},#{peerUserId},#{peerUserName},#{peerAvatar}," +
            "#{xyGoodsId},#{goodsTitle},#{goodsImage},#{lastMessageId},#{lastMessage},#{lastContentType}," +
            "#{lastMessageTime},#{unreadCount},#{topRank},#{visible},#{remoteCursor},#{syncedAt}" +
            ") ON CONFLICT(xianyu_account_id,cid) DO UPDATE SET " +
            "session_type=excluded.session_type,peer_user_id=excluded.peer_user_id," +
            "peer_user_name=COALESCE(NULLIF(excluded.peer_user_name,''),peer_user_name)," +
            "peer_avatar=COALESCE(NULLIF(excluded.peer_avatar,''),peer_avatar)," +
            "xy_goods_id=excluded.xy_goods_id,goods_title=excluded.goods_title,goods_image=excluded.goods_image," +
            "last_message_id=excluded.last_message_id,last_message=excluded.last_message," +
            "last_content_type=excluded.last_content_type,last_message_time=excluded.last_message_time," +
            "unread_count=excluded.unread_count,top_rank=excluded.top_rank,visible=excluded.visible," +
            "remote_cursor=excluded.remote_cursor,synced_at=excluded.synced_at")
    int upsert(XianyuChatConversation conversation);

    @Update("UPDATE xianyu_chat_conversation SET unread_count=0,synced_at=#{syncedAt} " +
            "WHERE xianyu_account_id=#{accountId} AND cid=#{cid}")
    int markRead(@Param("accountId") Long accountId, @Param("cid") String cid,
                 @Param("syncedAt") Long syncedAt);
}
