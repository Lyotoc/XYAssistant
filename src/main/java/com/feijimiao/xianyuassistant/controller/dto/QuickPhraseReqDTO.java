package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 快捷短语请求 DTO
 */
@Data
public class QuickPhraseReqDTO {
    
    /**
     * 主键ID（更新时必填）
     */
    private Long id;
    
    /**
     * 闲鱼账号ID
     */
    private Long accountId;
    
    /**
     * 短语内容
     */
    private String content;
    
    /**
     * 分类标签
     */
    private String category;
    
    /**
     * 排序顺序
     */
    private Integer sortOrder = 0;
}