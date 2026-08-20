package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

import java.util.List;

/**
 * 商品批量保存草稿响应DTO
 */
@Data
public class BatchSaveDraftRespDTO {
    /**
     * 实际保存成功的草稿ID列表
     */
    private List<Long> draftIds;

    /**
     * 被跳过的 goodsId 列表（如源商品无图）
     */
    private List<String> skipped;

    /**
     * 提示信息
     */
    private String message;
}
