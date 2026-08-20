package com.feijimiao.xianyuassistant.mapper;

import com.feijimiao.xianyuassistant.entity.MonitorExecutionLog;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface MonitorExecutionLogMapper {
    @Insert("INSERT INTO xianyu_monitor_execution_log (task_id, account_id, status, items_found, items_new, items_updated, duration_ms, error, started_at, finished_at) VALUES (#{taskId}, #{accountId}, #{status}, #{itemsFound}, #{itemsNew}, #{itemsUpdated}, #{durationMs}, #{error}, #{startedAt}, #{finishedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(MonitorExecutionLog log);

    @Update("UPDATE xianyu_monitor_execution_log SET status = #{status}, items_found = #{itemsFound}, items_new = #{itemsNew}, items_updated = #{itemsUpdated}, duration_ms = #{durationMs}, error = #{error}, finished_at = #{finishedAt} WHERE id = #{id}")
    int update(MonitorExecutionLog log);

    @Select("SELECT * FROM xianyu_monitor_execution_log WHERE id = #{id}")
    MonitorExecutionLog findById(@Param("id") Long id);

    @Select("SELECT * FROM xianyu_monitor_execution_log WHERE task_id = #{taskId} ORDER BY created_at DESC LIMIT #{limit} OFFSET #{offset}")
    List<MonitorExecutionLog> findByTaskId(@Param("taskId") Long taskId, @Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM xianyu_monitor_execution_log WHERE task_id = #{taskId}")
    int countByTaskId(@Param("taskId") Long taskId);

    @Select("SELECT COUNT(*) FROM xianyu_monitor_execution_log WHERE started_at >= datetime('now', '-1 day', 'localtime')")
    int countTodayExecutions();
}
