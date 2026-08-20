package com.feijimiao.xianyuassistant.mapper;

import com.feijimiao.xianyuassistant.entity.MonitorTask;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface MonitorTaskMapper {
    @Insert("INSERT INTO xianyu_monitor_task (account_id, keyword, price_min, price_max, publish_days, interval_minutes, enabled, category_id, fallback_account_id, use_proxy, proxy_url, filter_mode, filter_price_min, filter_price_max, filter_keywords_include, filter_keywords_exclude, filter_min_seller_credit, filter_location_pref, ai_filter_prompt, notify_enabled, notify_on_new, notify_on_price_drop, notify_channel_ids) VALUES (#{accountId}, #{keyword}, #{priceMin}, #{priceMax}, #{publishDays}, #{intervalMinutes}, #{enabled}, #{categoryId}, #{fallbackAccountId}, #{useProxy}, #{proxyUrl}, #{filterMode}, #{filterPriceMin}, #{filterPriceMax}, #{filterKeywordsInclude}, #{filterKeywordsExclude}, #{filterMinSellerCredit}, #{filterLocationPref}, #{aiFilterPrompt}, #{notifyEnabled}, #{notifyOnNew}, #{notifyOnPriceDrop}, #{notifyChannelIds})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(MonitorTask task);

    @Update("UPDATE xianyu_monitor_task SET account_id=#{accountId}, keyword=#{keyword}, price_min=#{priceMin}, price_max=#{priceMax}, publish_days=#{publishDays}, interval_minutes=#{intervalMinutes}, enabled=#{enabled}, category_id=#{categoryId}, fallback_account_id=#{fallbackAccountId}, use_proxy=#{useProxy}, proxy_url=#{proxyUrl}, filter_mode=#{filterMode}, filter_price_min=#{filterPriceMin}, filter_price_max=#{filterPriceMax}, filter_keywords_include=#{filterKeywordsInclude}, filter_keywords_exclude=#{filterKeywordsExclude}, filter_min_seller_credit=#{filterMinSellerCredit}, filter_location_pref=#{filterLocationPref}, ai_filter_prompt=#{aiFilterPrompt}, notify_enabled=#{notifyEnabled}, notify_on_new=#{notifyOnNew}, notify_on_price_drop=#{notifyOnPriceDrop}, notify_channel_ids=#{notifyChannelIds} WHERE id=#{id}")
    int update(MonitorTask task);

    @Delete("DELETE FROM xianyu_monitor_task WHERE id = #{id}")
    int deleteById(@Param("id") Long id);

    @Select("SELECT * FROM xianyu_monitor_task WHERE id = #{id}")
    MonitorTask findById(@Param("id") Long id);

    @Select("SELECT * FROM xianyu_monitor_task ORDER BY created_at DESC")
    List<MonitorTask> findAll();

    @Select("SELECT * FROM xianyu_monitor_task WHERE enabled = 1 ORDER BY created_at DESC")
    List<MonitorTask> findEnabled();

    @Select("SELECT * FROM xianyu_monitor_task WHERE enabled = #{enabled} ORDER BY created_at DESC")
    List<MonitorTask> findByEnabled(@Param("enabled") int enabled);

    @Select("SELECT * FROM xianyu_monitor_task WHERE category_id = #{categoryId} ORDER BY created_at DESC")
    List<MonitorTask> findByCategoryId(@Param("categoryId") Long categoryId);

    @Update("UPDATE xianyu_monitor_task SET last_run_at = #{lastRunAt}, last_error = #{lastError} WHERE id = #{id}")
    int updateRunStatus(MonitorTask task);

    @Select("SELECT COUNT(*) FROM xianyu_monitor_task")
    int countTotal();

    @Select("SELECT COUNT(*) FROM xianyu_monitor_task WHERE enabled = 1")
    int countEnabled();
}
