package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.*;
import com.feijimiao.xianyuassistant.service.OpportunityService;
import com.feijimiao.xianyuassistant.service.impl.OpportunityDiscoveryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 商机发现控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/opportunity")
@CrossOrigin(origins = "*")
public class OpportunityController {

    @Autowired
    private OpportunityService opportunityService;

    @Autowired
    private OpportunityDiscoveryService opportunityDiscoveryService;

    @PostMapping("/feed")
    public ResultObject<OpportunityFeedRespDTO> feed(@RequestBody OpportunityFeedReqDTO reqDTO) {
        return opportunityDiscoveryService.getFeed(reqDTO);
    }

    @GetMapping("/channels")
    public ResultObject<List<OpportunityChannelRespDTO>> channels(
            @RequestParam(required = false) Long accountId,
            @RequestParam(defaultValue = "false") boolean refresh) {
        return opportunityDiscoveryService.getChannels(accountId, refresh);
    }

    @PostMapping("/suggestions")
    public ResultObject<OpportunitySuggestionRespDTO> suggestions(
            @RequestBody OpportunitySuggestionReqDTO reqDTO) {
        return opportunityDiscoveryService.getSuggestions(reqDTO);
    }

    /**
     * 搜索商机商品
     */
    @PostMapping("/search")
    public ResultObject<OpportunitySearchPageRespDTO> search(@RequestBody OpportunitySearchReqDTO reqDTO) {
        try {
            log.info("搜索商机商品: keyword={}", reqDTO.getKeyword());
            return opportunityService.search(reqDTO);
        } catch (Exception e) {
            log.error("搜索商机商品失败", e);
            return ResultObject.failed("搜索失败: " + e.getMessage());
        }
    }

    /**
     * 获取商品详情图片，打开发布弹窗时按需调用。
     */
    @GetMapping("/item-images")
    public ResultObject<List<String>> getItemImages(@RequestParam String itemId,
                                                     @RequestParam(required = false) Long accountId) {
        return opportunityService.getItemImages(itemId, accountId);
    }

    /**
     * 获取商品卖家标识等线索详情。
     */
    @GetMapping("/item-detail")
    public ResultObject<OpportunityItemDetailRespDTO> getItemDetail(
            @RequestParam String itemId,
            @RequestParam(required = false) Long accountId) {
        return opportunityService.getItemDetail(itemId, accountId);
    }

    /**
     * AI分析商品
     */
    @PostMapping("/analyze")
    public ResultObject<OpportunityAnalyzeRespDTO> analyze(@RequestBody OpportunityAnalyzeReqDTO reqDTO) {
        try {
            log.info("AI分析商品: title={}", reqDTO.getTitle());
            return opportunityService.analyze(reqDTO);
        } catch (Exception e) {
            log.error("AI分析商品失败", e);
            return ResultObject.failed("分析失败: " + e.getMessage());
        }
    }

    /**
     * AI改写标题和描述
     */
    @PostMapping("/rewrite")
    public ResultObject<OpportunityRewriteRespDTO> rewrite(@RequestBody OpportunityRewriteReqDTO reqDTO) {
        try {
            log.info("AI改写商品: productId={}", reqDTO.getProductId());
            return opportunityService.rewrite(reqDTO);
        } catch (Exception e) {
            log.error("AI改写商品失败", e);
            return ResultObject.failed("改写失败: " + e.getMessage());
        }
    }

    /**
     * 发布到闲鱼
     */
    @PostMapping("/publish")
    public ResultObject<OpportunityPublishRespDTO> publish(@RequestBody OpportunityPublishReqDTO reqDTO) {
        try {
            log.info("发布商品到闲鱼: title={}", reqDTO.getTitle());
            return opportunityService.publish(reqDTO);
        } catch (Exception e) {
            log.error("发布商品到闲鱼失败", e);
            return ResultObject.failed("发布失败: " + e.getMessage());
        }
    }

    /**
     * 异步发布到闲鱼，立即返回taskId
     */
    @PostMapping("/publish-async")
    public ResultObject<String> publishAsync(@RequestBody OpportunityPublishReqDTO reqDTO) {
        try {
            log.info("异步发布商品到闲鱼: title={}", reqDTO.getTitle());
            String taskId = opportunityService.publishAsync(reqDTO);
            return ResultObject.success(taskId, "任务已创建");
        } catch (Exception e) {
            log.error("异步发布失败", e);
            return ResultObject.failed("创建任务失败: " + e.getMessage());
        }
    }

    /**
     * 获取热门趋势
     */
    @GetMapping("/trends")
    public ResultObject<List<OpportunityTrendRespDTO>> getTrends() {
        try {
            log.info("获取热门趋势");
            return opportunityService.getTrends();
        } catch (Exception e) {
            log.error("获取热门趋势失败", e);
            return ResultObject.failed("获取趋势失败: " + e.getMessage());
        }
    }

    /**
     * 获取统计数据
     */
    @GetMapping("/stats")
    public ResultObject<OpportunityStatsRespDTO> getStats() {
        try {
            log.info("获取商机统计数据");
            return opportunityService.getStats();
        } catch (Exception e) {
            log.error("获取商机统计数据失败", e);
            return ResultObject.failed("获取统计失败: " + e.getMessage());
        }
    }
}
