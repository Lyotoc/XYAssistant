package com.feijimiao.xianyuassistant.mapper;

import com.feijimiao.xianyuassistant.entity.NotificationEventConfig;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface NotificationEventConfigMapper {

    @Insert("INSERT INTO xianyu_notification_event_config (event_type, enabled, channel_ids) " +
            "VALUES (#{eventType}, #{enabled}, #{channelIds})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(NotificationEventConfig config);

    @Update("UPDATE xianyu_notification_event_config SET " +
            "enabled = #{enabled}, channel_ids = #{channelIds} " +
            "WHERE id = #{id}")
    int update(NotificationEventConfig config);

    @Delete("DELETE FROM xianyu_notification_event_config WHERE id = #{id}")
    int deleteById(@Param("id") Long id);

    @Select("SELECT * FROM xianyu_notification_event_config WHERE id = #{id}")
    NotificationEventConfig findById(@Param("id") Long id);

    @Select("SELECT * FROM xianyu_notification_event_config ORDER BY event_type")
    List<NotificationEventConfig> findAll();

    @Select("SELECT * FROM xianyu_notification_event_config WHERE event_type = #{eventType}")
    NotificationEventConfig findByEventType(@Param("eventType") String eventType);

    @Select("SELECT * FROM xianyu_notification_event_config WHERE enabled = 1")
    List<NotificationEventConfig> findEnabled();

    @Insert("INSERT OR REPLACE INTO xianyu_notification_event_config (event_type, enabled) VALUES (#{eventType}, #{enabled})")
    void upsert(@Param("eventType") String eventType, @Param("enabled") Integer enabled);
}
