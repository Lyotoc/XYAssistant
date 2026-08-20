package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.controller.dto.*;
import com.feijimiao.xianyuassistant.entity.PublishDraft;

import java.util.List;
import java.util.Map;

/**
 * 发布草稿服务接口
 */
public interface PublishDraftService {

    /**
     * 构建发布数据 Map（草稿 -> itemData），供单条与批量发布复用。
     * 图片解析失败的草稿将返回 images 为空列表的 itemData。
     */
    Map<String, Object> buildItemDataFromDraft(PublishDraft draft);

    /**
     * 解析草稿图片 JSON 字符串为 URL 列表。
     */
    List<String> parseImageUrls(String imagesJson);

    /**
     * 批量保存草稿：将指定账号下若干 XianyuGoodsInfo 组装为发布草稿。
     */
    BatchSaveDraftRespDTO batchSaveDrafts(BatchSaveDraftReqDTO req);

    /**
     * 草稿批量发布到多个目标账号（异步执行）。
     */
    BatchPublishDraftRespDTO batchPublishDrafts(BatchPublishDraftReqDTO req);

    /**
     * 查询批量发布进度。
     */
    BatchStatusRespDTO getBatchProgress(String batchId);

    /**
     * 异步执行草稿批量发布（草稿 × 目标账号串行，间隔 3s）。
     */
    void executeDraftBatch(String batchId, List<PublishDraft> drafts, List<Long> targetAccountIds);

    /**
     * AI 优化：基于当前表单原信息生成优化标题/描述与推荐售价。
     */
    AiOptimizeRespDTO aiOptimize(AiOptimizeReqDTO req);

    /**
     * 保存草稿
     *
     * @param draft 草稿实体
     * @return 草稿ID
     */
    Long saveDraft(PublishDraft draft);

    /**
     * 查询草稿列表
     *
     * @param accountId 闲鱼账号ID
     * @param status    状态（可选）
     * @param pageNum   页码
     * @param pageSize  每页数量
     * @return 草稿列表和分页信息
     */
    Map<String, Object> listDrafts(Long accountId, Integer status, int pageNum, int pageSize);

    /**
     * 获取草稿详情
     *
     * @param id 草稿ID
     * @return 草稿实体
     */
    PublishDraft getDraft(Long id);

    /**
     * 删除草稿
     *
     * @param id 草稿ID
     * @return 是否删除成功
     */
    boolean deleteDraft(Long id);

    /**
     * 从草稿发布到闲鱼
     *
     * @param draftId 草稿ID
     * @return 发布结果
     */
    XianyuBrowserPublisher.PublishResult publishFromDraft(Long draftId);

    /**
     * 异步从草稿发布到闲鱼，立即返回taskId
     *
     * @param draftId 草稿ID
     * @return taskId（可通过AsyncTaskService查询进度）
     */
    String publishFromDraftAsync(Long draftId);

    /**
     * 异步执行发布草稿（@Async 代理）
     */
    void executePublishFromDraft(String taskId, Long draftId);
}
