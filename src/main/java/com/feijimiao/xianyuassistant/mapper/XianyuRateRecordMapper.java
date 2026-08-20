package com.feijimiao.xianyuassistant.mapper;

import com.feijimiao.xianyuassistant.entity.XianyuRateRecord;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 评价记录Mapper
 */
@Mapper
public interface XianyuRateRecordMapper {
    
    /**
     * 插入评价记录
     */
    @Insert("INSERT INTO xianyu_rate_record (account_id, order_id, buyer_user_id, s_id, content, status) " +
            "VALUES (#{accountId}, #{orderId}, #{buyerUserId}, #{sId}, #{content}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(XianyuRateRecord record);
    
    /**
     * 更新评价记录
     */
    @Update("UPDATE xianyu_rate_record SET " +
            "status = #{status}, " +
            "error = #{error}, " +
            "sent_at = #{sentAt} " +
            "WHERE id = #{id}")
    int update(XianyuRateRecord record);
    
    /**
     * 根据ID查询
     */
    @Select("SELECT * FROM xianyu_rate_record WHERE id = #{id}")
    XianyuRateRecord findById(@Param("id") Long id);
    
    /**
     * 根据订单ID查询
     */
    @Select("SELECT * FROM xianyu_rate_record WHERE order_id = #{orderId}")
    XianyuRateRecord findByOrderId(@Param("orderId") String orderId);
    
    /**
     * 查询待评价记录
     */
    @Select("SELECT * FROM xianyu_rate_record " +
            "WHERE status = 0 " +
            "ORDER BY created_at ASC " +
            "LIMIT #{limit}")
    List<XianyuRateRecord> findPendingRecords(@Param("limit") int limit);
    
    /**
     * 查询账号的评价记录
     */
    @Select("SELECT * FROM xianyu_rate_record " +
            "WHERE account_id = #{accountId} " +
            "ORDER BY created_at DESC " +
            "LIMIT #{limit} OFFSET #{offset}")
    List<XianyuRateRecord> findByAccountId(@Param("accountId") Long accountId,
                                           @Param("limit") int limit,
                                           @Param("offset") int offset);
    
    /**
     * 统计账号的评价记录数量
     */
    @Select("SELECT COUNT(*) FROM xianyu_rate_record WHERE account_id = #{accountId}")
    int countByAccountId(@Param("accountId") Long accountId);
    
    /**
     * 统计待评价记录数量
     */
    @Select("SELECT COUNT(*) FROM xianyu_rate_record WHERE status = 0")
    int countPending();
    
    /**
     * 查询已评价记录（用于小红花发送）
     */
    @Select("SELECT * FROM xianyu_rate_record " +
            "WHERE status = 1 " +
            "ORDER BY sent_at ASC " +
            "LIMIT #{limit}")
    List<XianyuRateRecord> findRatedRecords(@Param("limit") int limit);
}