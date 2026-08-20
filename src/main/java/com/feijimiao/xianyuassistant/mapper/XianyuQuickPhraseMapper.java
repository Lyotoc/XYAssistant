package com.feijimiao.xianyuassistant.mapper;

import com.feijimiao.xianyuassistant.entity.XianyuQuickPhrase;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 快捷短语Mapper
 */
@Mapper
public interface XianyuQuickPhraseMapper {
    
    /**
     * 插入快捷短语
     */
    @Insert("INSERT INTO xianyu_quick_phrase (account_id, content, category, sort_order) " +
            "VALUES (#{accountId}, #{content}, #{category}, #{sortOrder})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(XianyuQuickPhrase phrase);
    
    /**
     * 更新快捷短语
     */
    @Update("UPDATE xianyu_quick_phrase SET " +
            "content = #{content}, " +
            "category = #{category}, " +
            "sort_order = #{sortOrder}, " +
            "updated_at = CURRENT_TIMESTAMP " +
            "WHERE id = #{id}")
    int update(XianyuQuickPhrase phrase);
    
    /**
     * 删除快捷短语
     */
    @Delete("DELETE FROM xianyu_quick_phrase WHERE id = #{id}")
    int deleteById(@Param("id") Long id);
    
    /**
     * 根据ID查询
     */
    @Select("SELECT * FROM xianyu_quick_phrase WHERE id = #{id}")
    XianyuQuickPhrase findById(@Param("id") Long id);
    
    /**
     * 查询账号的所有快捷短语
     */
    @Select("SELECT * FROM xianyu_quick_phrase " +
            "WHERE account_id = #{accountId} " +
            "ORDER BY sort_order ASC, created_at DESC")
    List<XianyuQuickPhrase> findByAccountId(@Param("accountId") Long accountId);
    
    /**
     * 根据分类查询
     */
    @Select("SELECT * FROM xianyu_quick_phrase " +
            "WHERE account_id = #{accountId} AND category = #{category} " +
            "ORDER BY sort_order ASC, created_at DESC")
    List<XianyuQuickPhrase> findByCategory(@Param("accountId") Long accountId, 
                                           @Param("category") String category);
    
    /**
     * 统计账号的快捷短语数量
     */
    @Select("SELECT COUNT(*) FROM xianyu_quick_phrase WHERE account_id = #{accountId}")
    int countByAccountId(@Param("accountId") Long accountId);
}