package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 快捷短语 DTO
 */
@Data
public class QuickPhraseDTO {
    
    /**
     * 主键ID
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
    private Integer sortOrder;
    
    /**
     * 创建时间
     */
    private LocalDateTime createdAt;
    
    /**
     * 更新时间
     */
    private LocalDateTime updatedAt;
}