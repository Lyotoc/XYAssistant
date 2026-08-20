package com.feijimiao.xianyuassistant.mapper;

import com.feijimiao.xianyuassistant.entity.XianyuNotificationChannel;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 通知渠道Mapper
 */
@Mapper
public interface XianyuNotificationChannelMapper {
    
    /**
     * 插入通知渠道
     */
    @Insert("INSERT INTO xianyu_notification_channel (type, name, config, enabled) " +
            "VALUES (#{type}, #{name}, #{config}, #{enabled})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(XianyuNotificationChannel channel);
    
    /**
     * 更新通知渠道
     */
    @Update("UPDATE xianyu_notification_channel SET " +
            "type = #{type}, " +
            "name = #{name}, " +
            "config = #{config}, " +
            "enabled = #{enabled}, " +
            "updated_at = CURRENT_TIMESTAMP " +
            "WHERE id = #{id}")
    int update(XianyuNotificationChannel channel);
    
    /**
     * 删除通知渠道
     */
    @Delete("DELETE FROM xianyu_notification_channel WHERE id = #{id}")
    int deleteById(@Param("id") Long id);
    
    /**
     * 根据ID查询
     */
    @Select("SELECT * FROM xianyu_notification_channel WHERE id = #{id}")
    XianyuNotificationChannel findById(@Param("id") Long id);
    
    /**
     * 查询所有通知渠道
     */
    @Select("SELECT * FROM xianyu_notification_channel ORDER BY created_at DESC")
    List<XianyuNotificationChannel> findAll();
    
    /**
     * 查询启用的通知渠道
     */
    @Select("SELECT * FROM xianyu_notification_channel WHERE enabled = 1 ORDER BY created_at DESC")
    List<XianyuNotificationChannel> findEnabled();
    
    /**
     * 根据类型查询
     */
    @Select("SELECT * FROM xianyu_notification_channel WHERE type = #{type} ORDER BY created_at DESC")
    List<XianyuNotificationChannel> findByType(@Param("type") String type);
}