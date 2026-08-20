package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

import java.util.List;

/**
 * 草稿批量发布请求DTO
 * <p>
 * 将选中的草稿发布到多个目标账号，目标账号由入参决定，与草稿归属账号解耦。
 */
@Data
public class BatchPublishDraftReqDTO {
    /**
     * 草稿ID列表
     */
    private List<Long> draftIds;

    /**
     * 目标账号ID列表（应排除草稿归属账号，前端控制）
     */
    private List<Long> targetAccountIds;
}
