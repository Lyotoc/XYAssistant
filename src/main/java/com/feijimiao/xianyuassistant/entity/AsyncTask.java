package com.feijimiao.xianyuassistant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("async_task")
public class AsyncTask {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String taskId;

    private String taskType;

    private String taskName;

    private Long accountId;

    private Integer total;

    private Integer successCount;

    private Integer failedCount;

    private Integer pendingCount;

    private String status;

    private String resultData;

    private String errorMessage;

    private String createdTime;

    private String updatedTime;

    public void incrementSuccess() {
        if (successCount == null) successCount = 0;
        successCount++;
        if (pendingCount != null && pendingCount > 0) pendingCount--;
    }

    public void incrementFailed() {
        if (failedCount == null) failedCount = 0;
        failedCount++;
        if (pendingCount != null && pendingCount > 0) pendingCount--;
    }
}
