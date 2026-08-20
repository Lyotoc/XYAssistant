package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

import java.util.List;

/**
 * 批量发布请求DTO
 */
@Data
public class BatchPublishReqDTO {
    private List<Long> accountIds;
    private List<Long> materialIds;
}
