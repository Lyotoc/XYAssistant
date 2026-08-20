package com.feijimiao.xianyuassistant.mapper;

import com.feijimiao.xianyuassistant.entity.MonitorFilterLog;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface MonitorFilterLogMapper {
    @Insert("INSERT INTO xianyu_monitor_filter_log (task_id, item_id, item_title, filter_mode, passed, reason, notified) VALUES (#{taskId}, #{itemId}, #{itemTitle}, #{filterMode}, #{passed}, #{reason}, #{notified})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(MonitorFilterLog log);

    @Select("SELECT * FROM xianyu_monitor_filter_log WHERE task_id = #{taskId} ORDER BY created_at DESC LIMIT #{limit} OFFSET #{offset}")
    List<MonitorFilterLog> findByTaskId(@Param("taskId") Long taskId, @Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM xianyu_monitor_filter_log WHERE task_id = #{taskId}")
    int countByTaskId(@Param("taskId") Long taskId);

    @Select("SELECT * FROM xianyu_monitor_filter_log WHERE task_id = #{taskId} AND passed = #{passed} ORDER BY created_at DESC LIMIT #{limit} OFFSET #{offset}")
    List<MonitorFilterLog> findByTaskIdAndPassed(@Param("taskId") Long taskId, @Param("passed") int passed, @Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM xianyu_monitor_filter_log WHERE task_id = #{taskId} AND passed = #{passed}")
    int countByTaskIdAndPassed(@Param("taskId") Long taskId, @Param("passed") int passed);
}
