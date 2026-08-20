package com.feijimiao.xianyuassistant.mapper;

import com.feijimiao.xianyuassistant.entity.XianyuNotificationLog;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 通知日志Mapper
 */
@Mapper
public interface XianyuNotificationLogMapper {
    
    /**
     * 插入通知日志
     */
    @Insert("INSERT INTO xianyu_notification_log (channel_id, event_type, title, content, status, error, context_key) " +
            "VALUES (#{channelId}, #{eventType}, #{title}, #{content}, #{status}, #{error}, #{contextKey})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(XianyuNotificationLog log);
    
    /**
     * 更新通知日志
     */
    @Update("UPDATE xianyu_notification_log SET " +
            "status = #{status}, " +
            "error = #{error}, " +
            "sent_at = #{sentAt} " +
            "WHERE id = #{id}")
    int update(XianyuNotificationLog log);
    
    /**
     * 根据ID查询
     */
    @Select("SELECT * FROM xianyu_notification_log WHERE id = #{id}")
    XianyuNotificationLog findById(@Param("id") Long id);
    
    /**
     * 查询所有通知日志
     */
    @Select("SELECT * FROM xianyu_notification_log ORDER BY created_at DESC LIMIT #{limit} OFFSET #{offset}")
    List<XianyuNotificationLog> findAll(@Param("limit") int limit, @Param("offset") int offset);
    
    /**
     * 根据事件类型查询
     */
    @Select("SELECT * FROM xianyu_notification_log WHERE event_type = #{eventType} ORDER BY created_at DESC LIMIT #{limit} OFFSET #{offset}")
    List<XianyuNotificationLog> findByEventType(@Param("eventType") String eventType,
                                                @Param("limit") int limit,
                                                @Param("offset") int offset);
    
    /**
     * 根据状态查询
     */
    @Select("SELECT * FROM xianyu_notification_log WHERE status = #{status} ORDER BY created_at DESC LIMIT #{limit} OFFSET #{offset}")
    List<XianyuNotificationLog> findByStatus(@Param("status") Integer status,
                                             @Param("limit") int limit,
                                             @Param("offset") int offset);
    
    /**
     * 统计通知日志数量
     */
    @Select("SELECT COUNT(*) FROM xianyu_notification_log")
    int countAll();
    
    /**
     * 根据事件类型统计
     */
    @Select("SELECT COUNT(*) FROM xianyu_notification_log WHERE event_type = #{eventType}")
    int countByEventType(@Param("eventType") String eventType);
    
    /**
     * 根据状态统计
     */
    @Select("SELECT COUNT(*) FROM xianyu_notification_log WHERE status = #{status}")
    int countByStatus(@Param("status") Integer status);

    /**
     * 根据上下文键查询
     */
    @Select("SELECT * FROM xianyu_notification_log WHERE context_key = #{contextKey} ORDER BY created_at DESC LIMIT #{limit} OFFSET #{offset}")
    List<XianyuNotificationLog> findByContextKey(@Param("contextKey") String contextKey,
                                                 @Param("limit") int limit,
                                                 @Param("offset") int offset);

    /**
     * 根据上下文键统计
     */
    @Select("SELECT COUNT(*) FROM xianyu_notification_log WHERE context_key = #{contextKey}")
    int countByContextKey(@Param("contextKey") String contextKey);

    /**
     * 根据上下文键模糊查询
     */
    @Select("SELECT * FROM xianyu_notification_log WHERE context_key LIKE #{contextKey} ORDER BY created_at DESC LIMIT #{limit} OFFSET #{offset}")
    List<XianyuNotificationLog> findByContextKeyLike(@Param("contextKey") String contextKey,
                                                     @Param("limit") int limit,
                                                     @Param("offset") int offset);

    /**
     * 根据上下文键模糊统计
     */
    @Select("SELECT COUNT(*) FROM xianyu_notification_log WHERE context_key LIKE #{contextKey}")
    int countByContextKeyLike(@Param("contextKey") String contextKey);

    /**
     * 根据ID列表批量删除
     */
    @Delete("<script>DELETE FROM xianyu_notification_log WHERE id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    int deleteByIds(@Param("ids") List<Long> ids);

    /**
     * 删除指定时间之前创建的通知日志
     */
    @Delete("DELETE FROM xianyu_notification_log WHERE created_at < #{cutoff}")
    int deleteCreatedBefore(@Param("cutoff") LocalDateTime cutoff);
}
