package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

/**
 * 搜索商机商品请求DTO
 */
@Data
public class OpportunitySearchReqDTO {
    private String keyword;
    private String sourceType;
    private Long accountId;
    private Integer pageNum = 1;
    /**
     * 每页数量。
     * 关键词搜索默认 30（PC HAR rowsPerPage=30）；
     * 店铺模式后端会钳制到 ≤20，超限时再降到 10 重试。
     */
    private Integer pageSize = 30;
    /** 店铺模式（sourceType=shop）下的卖家 userId，前端从店铺链接解析 */
    private String userId;
}
