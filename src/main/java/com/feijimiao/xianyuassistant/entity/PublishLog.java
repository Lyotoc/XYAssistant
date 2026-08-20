package com.feijimiao.xianyuassistant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 发布日志实体类
 */
@Data
@TableName("publish_log")
public class PublishLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long accountId;

    private String title;

    private String description;

    private String price;

    /**
     * 状态：pending / publishing / success / failed
     */
    private String status;

    private String itemUrl;

    private String itemId;

    private String errorMessage;

    private String resolvedAddress;

    /**
     * 失败时的截图（base64）
     */
    private String screenshot;

    private String createdTime;

    private String updatedTime;
}
