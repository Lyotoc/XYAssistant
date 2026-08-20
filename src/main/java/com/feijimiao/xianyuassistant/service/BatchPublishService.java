package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.controller.dto.AllItemsReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.BatchStatusRespDTO;
import com.feijimiao.xianyuassistant.entity.OpportunityProduct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.feijimiao.xianyuassistant.entity.AsyncTask;

/**
 * 批量发布服务
 */
@Slf4j
@Service
public class BatchPublishService {

    @Autowired
    private XianyuBrowserPublisher xianyuBrowserPublisher;

    @Autowired
    private AccountService accountService;

    @Autowired
    private ItemService itemService;

    @Autowired
    private AsyncTaskService asyncTaskService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    // 内存状态缓存（24小时TTL）
    private final ConcurrentHashMap<String, BatchStatusRespDTO> batchCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> batchCreateTime = new ConcurrentHashMap<>();

    private static final long CACHE_TTL_MS = 24 * 60 * 60 * 1000; // 24小时
    private static final long PUBLISH_INTERVAL_MS = 3000; // 发布间隔3秒

    /**
     * 创建批量发布任务
     */
    public String createBatchTask(List<Long> accountIds, List<Long> materialIds) {
        AsyncTask task = asyncTaskService.createTask(
                "batch_publish", "批量发布商品", null, accountIds.size() * materialIds.size());
        String batchId = task.getTaskId();

        BatchStatusRespDTO status = new BatchStatusRespDTO();
        status.setBatchId(batchId);
        status.setTotal(accountIds.size() * materialIds.size());
        status.setSuccessCount(0);
        status.setFailedCount(0);
        status.setPendingCount(status.getTotal());
        status.setStatus("running");
        status.setAccountStatuses(new ConcurrentHashMap<>());

        // 初始化每个账号的状态
        for (Long accountId : accountIds) {
            BatchStatusRespDTO.AccountPublishStatus accountStatus = new BatchStatusRespDTO.AccountPublishStatus();
            accountStatus.setAccountId(accountId);
            accountStatus.setStatus("pending");
            accountStatus.setTotal(materialIds.size());
            accountStatus.setSuccessCount(0);
            accountStatus.setFailedCount(0);
            accountStatus.setPublishedUrls(new ArrayList<>());
            status.getAccountStatuses().put(String.valueOf(accountId), accountStatus);
        }

        batchCache.put(batchId, status);
        batchCreateTime.put(batchId, System.currentTimeMillis());
        persistBatchStatus(status);

        return batchId;
    }

    /**
     * 异步执行批量发布
     */
    @Async
    public void executeBatch(String batchId, List<Long> accountIds, List<OpportunityProduct> materials) {
        BatchStatusRespDTO status = batchCache.get(batchId);
        if (status == null) {
            log.error("批量任务不存在: batchId={}", batchId);
            return;
        }

        try {
            for (Long accountId : accountIds) {
                BatchStatusRespDTO.AccountPublishStatus accountStatus = status.getAccountStatuses().get(String.valueOf(accountId));
                if (accountStatus == null) {
                    continue;
                }

                accountStatus.setStatus("running");

                // 获取Cookie
                String cookie = accountService.getCookieByAccountId(accountId);
                if (cookie == null || cookie.isEmpty()) {
                    accountStatus.setStatus("failed");
                    accountStatus.setErrorMessage("Cookie为空");
                    int skipped = materials.size();
                    accountStatus.setFailedCount(skipped);
                    status.setFailedCount(status.getFailedCount() + skipped);
                    status.setPendingCount(Math.max(0, status.getPendingCount() - skipped));
                    persistBatchStatus(status);
                    continue;
                }

                // 逐个发布商品
                for (OpportunityProduct material : materials) {
                    try {
                        // 构建商品数据
                        Map<String, Object> itemData = buildItemData(material);

                        // 调用发布
                        XianyuBrowserPublisher.PublishResult result = xianyuBrowserPublisher.publishItem(itemData, cookie, accountId);

                        if (result.isSuccess()) {
                            accountStatus.setSuccessCount(accountStatus.getSuccessCount() + 1);
                            if (result.getItemUrl() != null) {
                                accountStatus.getPublishedUrls().add(result.getItemUrl());
                            }
                            status.setSuccessCount(status.getSuccessCount() + 1);
                        } else {
                            accountStatus.setFailedCount(accountStatus.getFailedCount() + 1);
                            status.setFailedCount(status.getFailedCount() + 1);
                        }
                        status.setPendingCount(status.getPendingCount() - 1);
                        persistBatchStatus(status);

                        // 发布间隔
                        Thread.sleep(PUBLISH_INTERVAL_MS);

                    } catch (Exception e) {
                        log.error("批量发布单个商品失败: accountId={}, productId={}", accountId, material.getId(), e);
                        accountStatus.setFailedCount(accountStatus.getFailedCount() + 1);
                        status.setFailedCount(status.getFailedCount() + 1);
                        status.setPendingCount(status.getPendingCount() - 1);
                        persistBatchStatus(status);
                    }
                }

                // 发布后同步商品列表
                syncAccountItems(accountId);

                // 更新账号状态
                if (accountStatus.getFailedCount() == 0) {
                    accountStatus.setStatus("success");
                } else if (accountStatus.getSuccessCount() == 0) {
                    accountStatus.setStatus("failed");
                } else {
                    accountStatus.setStatus("partial");
                }
            }

            status.setStatus("completed");
            persistBatchStatus(status);
            log.info("批量发布完成: batchId={}, success={}, failed={}", batchId, status.getSuccessCount(), status.getFailedCount());

        } catch (Exception e) {
            log.error("批量发布执行失败: batchId={}", batchId, e);
            status.setStatus("failed");
            persistBatchStatus(status);
        }
    }

    /**
     * 获取批量任务状态
     */
    public BatchStatusRespDTO getBatchStatus(String batchId) {
        // 清理过期缓存
        cleanExpiredCache();

        BatchStatusRespDTO cached = batchCache.get(batchId);
        if (cached != null) return cached;
        AsyncTask task = asyncTaskService.getTask(batchId);
        if (task == null || task.getResultData() == null || task.getResultData().isBlank()) return null;
        try {
            BatchStatusRespDTO restored = objectMapper.readValue(task.getResultData(), BatchStatusRespDTO.class);
            if (!"running".equals(task.getStatus())) {
                restored.setStatus(task.getStatus());
            }
            return restored;
        } catch (Exception e) {
            log.warn("解析批量任务快照失败: batchId={}", batchId, e);
            return null;
        }
    }

    /**
     * 获取批量任务状态（不清理缓存，供异步执行线程持有同一引用）
     */
    public BatchStatusRespDTO getBatchStatusRaw(String batchId) {
        return batchCache.get(batchId);
    }

    /**
     * 创建草稿批量发布任务：草稿 × 目标账号。
     * 仅初始化进度缓存与每个目标账号的状态，不在本方法发布。
     *
     * @param targetAccountIds 目标账号ID列表
     * @param draftCount       草稿数量
     * @return 批次ID
     */
    public String createDraftBatchTask(List<Long> targetAccountIds, int draftCount) {
        AsyncTask task = asyncTaskService.createTask(
                "batch_publish_draft", "草稿批量发布", null, targetAccountIds.size() * draftCount);
        String batchId = task.getTaskId();

        BatchStatusRespDTO status = new BatchStatusRespDTO();
        status.setBatchId(batchId);
        int total = targetAccountIds.size() * draftCount;
        status.setTotal(total);
        status.setSuccessCount(0);
        status.setFailedCount(0);
        status.setPendingCount(total);
        status.setStatus("running");
        status.setAccountStatuses(new ConcurrentHashMap<>());

        for (Long accountId : targetAccountIds) {
            BatchStatusRespDTO.AccountPublishStatus accountStatus = new BatchStatusRespDTO.AccountPublishStatus();
            accountStatus.setAccountId(accountId);
            accountStatus.setStatus("pending");
            accountStatus.setTotal(draftCount);
            accountStatus.setSuccessCount(0);
            accountStatus.setFailedCount(0);
            accountStatus.setPublishedUrls(new ArrayList<>());
            status.getAccountStatuses().put(String.valueOf(accountId), accountStatus);
        }

        batchCache.put(batchId, status);
        batchCreateTime.put(batchId, System.currentTimeMillis());
        persistBatchStatus(status);

        log.info("创建草稿批量发布任务: batchId={}, targetAccounts={}, drafts={}, total={}",
                batchId, targetAccountIds.size(), draftCount, total);
        return batchId;
    }

    /**
     * 构建商品数据
     */
    private Map<String, Object> buildItemData(OpportunityProduct product) {
        Map<String, Object> itemData = new HashMap<>();

        // 图片URL列表
        List<String> images = new ArrayList<>();
        if (product.getImageUrl() != null && !product.getImageUrl().isEmpty()) {
            images.add(product.getImageUrl());
        }
        itemData.put("images", images);

        // 标题
        itemData.put("title", product.getTitle());

        // 描述（使用标题作为默认描述）
        itemData.put("description", product.getTitle());

        // 价格
        itemData.put("price", product.getPrice());

        // 地址（从地址池获取）
        itemData.put("address", null); // 将由 XianyuBrowserPublisher 从地址池获取

        return itemData;
    }

    /**
     * 发布后同步商品列表
     */
    private void syncAccountItems(Long accountId) {
        try {
            log.info("批量发布后同步账号 {} 的商品列表", accountId);
            AllItemsReqDTO syncReq = new AllItemsReqDTO();
            syncReq.setXianyuAccountId(accountId);
            syncReq.setPageSize(50);
            syncReq.setMaxPages(1);
            itemService.refreshItems(syncReq);
            log.info("批量发布后商品同步完成: accountId={}", accountId);
        } catch (Exception e) {
            log.warn("批量发布后商品同步失败，不影响发布结果: accountId={}, error={}", accountId, e.getMessage());
        }
    }

    public void persistBatchStatus(BatchStatusRespDTO status) {
        try {
            asyncTaskService.updateSnapshot(
                    status.getBatchId(), status.getSuccessCount(), status.getFailedCount(),
                    status.getPendingCount(), status.getStatus(),
                    objectMapper.writeValueAsString(status), null);
        } catch (Exception e) {
            log.error("持久化批量发布状态失败: batchId={}", status.getBatchId(), e);
        }
    }

    /**
     * 清理过期缓存
     */
    private void cleanExpiredCache() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, Long>> it = batchCreateTime.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Long> entry = it.next();
            if (now - entry.getValue() > CACHE_TTL_MS) {
                batchCache.remove(entry.getKey());
                it.remove();
                log.info("清理过期批量任务缓存: batchId={}", entry.getKey());
            }
        }
    }
}
