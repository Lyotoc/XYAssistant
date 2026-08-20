package com.feijimiao.xianyuassistant.mapper;

import com.feijimiao.xianyuassistant.entity.MonitorCategory;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface MonitorCategoryMapper {
    @Insert("INSERT INTO xianyu_monitor_category (name, sort_order) VALUES (#{name}, #{sortOrder})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(MonitorCategory category);

    @Update("UPDATE xianyu_monitor_category SET name = #{name}, sort_order = #{sortOrder} WHERE id = #{id}")
    int update(MonitorCategory category);

    @Delete("DELETE FROM xianyu_monitor_category WHERE id = #{id}")
    int deleteById(@Param("id") Long id);

    @Select("SELECT * FROM xianyu_monitor_category WHERE id = #{id}")
    MonitorCategory findById(@Param("id") Long id);

    @Select("SELECT * FROM xianyu_monitor_category ORDER BY sort_order ASC, id ASC")
    List<MonitorCategory> findAll();
}
