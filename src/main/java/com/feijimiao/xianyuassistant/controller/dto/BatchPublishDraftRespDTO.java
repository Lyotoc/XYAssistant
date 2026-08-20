package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 草稿批量发布响应DTO
 */
@Data
public class BatchPublishDraftRespDTO {
    /**
     * 批次ID（异步任务ID）
     */
    private String batchId;

    /**
     * 总任务数 = draftIds.size * targetAccountIds.size
     */
    private Integer total;

    /**
     * 提示信息
     */
    private String message;
}
