package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.*;

import java.util.List;

/**
 * 商机发现服务接口
 */
public interface OpportunityService {

    /**
     * 搜索商机商品
     */
    ResultObject<OpportunitySearchPageRespDTO> search(OpportunitySearchReqDTO reqDTO);

    /** 按需获取商机商品的完整图片列表。 */
    ResultObject<List<String>> getItemImages(String itemId, Long accountId);

    /** 按需获取商机商品详情中的卖家标识和图片。 */
    ResultObject<OpportunityItemDetailRespDTO> getItemDetail(String itemId, Long accountId);

    /**
     * AI分析商品
     */
    ResultObject<OpportunityAnalyzeRespDTO> analyze(OpportunityAnalyzeReqDTO reqDTO);

    /**
     * AI改写标题和描述
     */
    ResultObject<OpportunityRewriteRespDTO> rewrite(OpportunityRewriteReqDTO reqDTO);

    /**
     * 发布到闲鱼
     */
    ResultObject<OpportunityPublishRespDTO> publish(OpportunityPublishReqDTO reqDTO);

    /**
     * 异步发布到闲鱼，立即返回taskId
     */
    String publishAsync(OpportunityPublishReqDTO reqDTO);

    /**
     * 异步执行发布（@Async 代理）
     */
    void executePublishAsync(String taskId, OpportunityPublishReqDTO reqDTO);

    /**
     * 获取热门趋势
     */
    ResultObject<List<OpportunityTrendRespDTO>> getTrends();

    /**
     * 获取统计数据
     */
    ResultObject<OpportunityStatsRespDTO> getStats();
}
