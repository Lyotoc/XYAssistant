package com.feijimiao.xianyuassistant.mapper;

import com.feijimiao.xianyuassistant.entity.MonitorPriceHistory;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface MonitorPriceHistoryMapper {
    @Insert("INSERT INTO xianyu_monitor_price_history (item_id, task_id, old_price, new_price) VALUES (#{itemId}, #{taskId}, #{oldPrice}, #{newPrice})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(MonitorPriceHistory history);

    @Select("SELECT * FROM xianyu_monitor_price_history WHERE item_id = #{itemId} ORDER BY recorded_at ASC")
    List<MonitorPriceHistory> findByItemId(@Param("itemId") String itemId);
}
