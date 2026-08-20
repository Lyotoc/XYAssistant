package com.feijimiao.xianyuassistant.mapper;

import com.feijimiao.xianyuassistant.entity.MonitorItem;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface MonitorItemMapper {
    @Insert("INSERT INTO xianyu_monitor_item (task_id, item_id, title, price, last_price, price_changed, seller_id, seller_name, seller_credit, image_url, item_url, publish_time, first_seen_at, last_seen_at, processed, filter_passed, ai_filter_cached) VALUES (#{taskId}, #{itemId}, #{title}, #{price}, #{lastPrice}, #{priceChanged}, #{sellerId}, #{sellerName}, #{sellerCredit}, #{imageUrl}, #{itemUrl}, #{publishTime}, COALESCE(#{firstSeenAt}, datetime('now','localtime')), COALESCE(#{lastSeenAt}, datetime('now','localtime')), 0, #{filterPassed}, #{aiFilterCached})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(MonitorItem item);

    @Update("UPDATE xianyu_monitor_item SET title=#{title}, price=#{price}, last_price=#{lastPrice}, price_changed=#{priceChanged}, seller_name=#{sellerName}, seller_credit=#{sellerCredit}, image_url=#{imageUrl}, item_url=#{itemUrl}, last_seen_at=COALESCE(#{lastSeenAt}, datetime('now','localtime')), processed=#{processed}, filter_passed=#{filterPassed}, ai_filter_cached=#{aiFilterCached} WHERE id=#{id}")
    int update(MonitorItem item);

    @Select("SELECT * FROM xianyu_monitor_item WHERE task_id = #{taskId} AND item_id = #{itemId}")
    MonitorItem findByTaskAndItemId(@Param("taskId") Long taskId, @Param("itemId") String itemId);

    @Select("SELECT * FROM xianyu_monitor_item WHERE id = #{id}")
    MonitorItem findById(@Param("id") Long id);

    @Select("SELECT * FROM xianyu_monitor_item t1 INNER JOIN (SELECT item_id, MAX(last_seen_at) AS max_seen FROM xianyu_monitor_item WHERE task_id = #{taskId} GROUP BY item_id) t2 ON t1.item_id = t2.item_id AND t1.last_seen_at = t2.max_seen ORDER BY t1.last_seen_at DESC LIMIT #{limit} OFFSET #{offset}")
    List<MonitorItem> findLatestByTaskId(@Param("taskId") Long taskId, @Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT COUNT(DISTINCT item_id) FROM xianyu_monitor_item WHERE task_id = #{taskId}")
    int countDistinctByTaskId(@Param("taskId") Long taskId);

    @Select("SELECT * FROM xianyu_monitor_item t1 INNER JOIN (SELECT item_id, MAX(last_seen_at) AS max_seen FROM xianyu_monitor_item WHERE task_id IN (SELECT id FROM xianyu_monitor_task WHERE category_id = #{categoryId}) GROUP BY item_id) t2 ON t1.item_id = t2.item_id AND t1.last_seen_at = t2.max_seen ORDER BY t1.last_seen_at DESC LIMIT #{limit} OFFSET #{offset}")
    List<MonitorItem> findLatestByCategoryId(@Param("categoryId") Long categoryId, @Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT COUNT(DISTINCT item_id) FROM xianyu_monitor_item WHERE task_id IN (SELECT id FROM xianyu_monitor_task WHERE category_id = #{categoryId})")
    int countDistinctByCategoryId(@Param("categoryId") Long categoryId);

    @Select("SELECT * FROM xianyu_monitor_item t1 INNER JOIN (SELECT item_id, MAX(last_seen_at) AS max_seen FROM xianyu_monitor_item GROUP BY item_id) t2 ON t1.item_id = t2.item_id AND t1.last_seen_at = t2.max_seen ORDER BY t1.last_seen_at DESC LIMIT #{limit} OFFSET #{offset}")
    List<MonitorItem> findLatestAll(@Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT COUNT(DISTINCT item_id) FROM xianyu_monitor_item")
    int countDistinctAll();

    @Select("SELECT COUNT(*) FROM xianyu_monitor_item WHERE first_seen_at >= datetime('now', '-1 day', 'localtime')")
    int countTodayNew();

    @Select("SELECT COUNT(*) FROM xianyu_monitor_item WHERE price_changed = -1 AND last_seen_at >= datetime('now', '-1 day', 'localtime')")
    int countTodayPriceDrops();

    @Select("SELECT * FROM xianyu_monitor_item WHERE task_id = #{taskId} AND ai_filter_cached = 0 AND filter_passed IS NULL")
    List<MonitorItem> findUncachedAiItems(@Param("taskId") Long taskId);
}
