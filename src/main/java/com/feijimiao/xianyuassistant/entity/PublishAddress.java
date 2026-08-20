package com.feijimiao.xianyuassistant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 发布地址池实体类
 */
@Data
@TableName("publish_address")
public class PublishAddress {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 地址名称
     */
    private String name;

    /**
     * 搜索关键词（用于Playwright搜索）
     */
    private String searchKeyword;

    /**
     * 账号范围（null=全局）
     */
    private Long accountId;

    /**
     * 随机权重（默认1）
     */
    private Integer weight;

    /**
     * 排序
     */
    private Integer sortOrder;

    /**
     * 是否启用
     */
    private Boolean isEnabled;

    /**
     * 使用次数
     */
    private Integer useCount;

    /**
     * 最后使用时间
     */
    private String lastUsedAt;

    /**
     * 备注
     */
    private String remark;

    private String createdTime;

    private String updatedTime;
}
