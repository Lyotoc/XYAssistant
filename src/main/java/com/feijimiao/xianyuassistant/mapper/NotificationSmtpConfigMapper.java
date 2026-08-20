package com.feijimiao.xianyuassistant.mapper;

import com.feijimiao.xianyuassistant.entity.NotificationSmtpConfig;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface NotificationSmtpConfigMapper {

    @Select("SELECT * FROM xianyu_notification_smtp_config ORDER BY id ASC LIMIT 1")
    NotificationSmtpConfig findFirst();

    @Select("SELECT * FROM xianyu_notification_smtp_config WHERE id = #{id}")
    NotificationSmtpConfig findById(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM xianyu_notification_smtp_config")
    int count();

    @Insert("INSERT INTO xianyu_notification_smtp_config (name, description, host, port, username, password, from_addr, ssl_enabled) " +
            "VALUES (#{name}, #{description}, #{host}, #{port}, #{username}, #{password}, #{fromAddr}, #{sslEnabled})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(NotificationSmtpConfig config);

    @Update("UPDATE xianyu_notification_smtp_config SET " +
            "name = #{name}, description = #{description}, host = #{host}, port = #{port}, " +
            "username = #{username}, password = #{password}, from_addr = #{fromAddr}, " +
            "ssl_enabled = #{sslEnabled} " +
            "WHERE id = #{id}")
    int update(NotificationSmtpConfig config);

    @Delete("DELETE FROM xianyu_notification_smtp_config WHERE id = #{id}")
    int deleteById(@Param("id") Long id);

    @Select("SELECT * FROM xianyu_notification_smtp_config ORDER BY id ASC")
    List<NotificationSmtpConfig> findAll();

    @Select("SELECT * FROM xianyu_notification_smtp_config WHERE id IN (${ids}) ORDER BY id ASC")
    List<NotificationSmtpConfig> findByIds(@Param("ids") String ids);
}
