package com.feijimiao.xianyuassistant.controller.dto;

import lombok.Data;

import java.util.List;

/**
 * 商机搜索分页响应DTO
 */
@Data
public class OpportunitySearchPageRespDTO {
    private List<OpportunitySearchRespDTO> list;
    private boolean hasNextPage;
    private int totalCount;
    private int totalPage;
    private int currentPage;
    private int pageSize;
    /** 本页搜索实际使用的闲鱼账号，后续详情请求必须复用同一登录态。 */
    private Long accountIdUsed;
}
