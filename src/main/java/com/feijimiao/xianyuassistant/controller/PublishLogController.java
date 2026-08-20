package com.feijimiao.xianyuassistant.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.BatchPublishReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.BatchPublishRespDTO;
import com.feijimiao.xianyuassistant.controller.dto.BatchStatusRespDTO;
import com.feijimiao.xianyuassistant.controller.dto.PublishLogRespDTO;
import com.feijimiao.xianyuassistant.entity.OpportunityProduct;
import com.feijimiao.xianyuassistant.entity.PublishLog;
import com.feijimiao.xianyuassistant.mapper.OpportunityProductMapper;
import com.feijimiao.xianyuassistant.service.BatchPublishService;
import com.feijimiao.xianyuassistant.service.PublishLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 发布日志和批量发布控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/publish")
@CrossOrigin(origins = "*")
public class PublishLogController {

    @Autowired
    private PublishLogService publishLogService;

    @Autowired
    private BatchPublishService batchPublishService;

    @Autowired
    private OpportunityProductMapper productMapper;

    /**
     * 查询发布日志
     */
    @GetMapping("/logs")
    public ResultObject<IPage<PublishLogRespDTO>> listLogs(
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        try {
            log.info("查询发布日志: accountId={}, status={}, page={}, pageSize={}", accountId, status, page, pageSize);
            IPage<PublishLog> logPage = publishLogService.listLogs(accountId, status, page, pageSize);

            // 转换为 DTO
            IPage<PublishLogRespDTO> respPage = logPage.convert(this::convertToDTO);
            return ResultObject.success(respPage);
        } catch (Exception e) {
            log.error("查询发布日志失败", e);
            return ResultObject.failed("查询失败: " + e.getMessage());
        }
    }

    /**
     * 清空发布日志
     */
    @DeleteMapping("/logs/clear")
    public ResultObject<Void> clearLogs() {
        try {
            log.info("清空发布日志");
            publishLogService.clearLogs();
            return ResultObject.success(null);
        } catch (Exception e) {
            log.error("清空发布日志失败", e);
            return ResultObject.failed("清空失败: " + e.getMessage());
        }
    }

    /**
     * 创建批量发布任务
     */
    @PostMapping("/batch")
    public ResultObject<BatchPublishRespDTO> createBatchPublish(@RequestBody BatchPublishReqDTO reqDTO) {
        try {
            log.info("创建批量发布任务: accountIds={}, materialIds={}", reqDTO.getAccountIds(), reqDTO.getMaterialIds());

            // 参数校验
            if (reqDTO.getAccountIds() == null || reqDTO.getAccountIds().isEmpty()) {
                return ResultObject.failed("账号ID列表不能为空");
            }
            if (reqDTO.getMaterialIds() == null || reqDTO.getMaterialIds().isEmpty()) {
                return ResultObject.failed("素材ID列表不能为空");
            }

            List<Long> accountIds = reqDTO.getAccountIds().stream()
                    .filter(java.util.Objects::nonNull).distinct().toList();
            if (accountIds.isEmpty()) {
                return ResultObject.failed("账号ID列表中没有有效账号");
            }

            // 查询素材列表
            List<OpportunityProduct> materials = productMapper.selectBatchIds(reqDTO.getMaterialIds());
            if (materials.isEmpty()) {
                return ResultObject.failed("未找到有效的素材");
            }

            // 创建批量任务
            List<Long> materialIds = materials.stream().map(OpportunityProduct::getId).toList();
            String batchId = batchPublishService.createBatchTask(accountIds, materialIds);

            // 异步执行
            batchPublishService.executeBatch(batchId, accountIds, materials);

            // 返回结果
            BatchPublishRespDTO resp = new BatchPublishRespDTO();
            resp.setBatchId(batchId);
            resp.setTotal(accountIds.size() * materials.size());
            resp.setMessage("批量发布任务已创建");

            return ResultObject.success(resp);
        } catch (Exception e) {
            log.error("创建批量发布任务失败", e);
            return ResultObject.failed("创建失败: " + e.getMessage());
        }
    }

    /**
     * 查询批量发布任务状态
     */
    @GetMapping("/batch/{batchId}/status")
    public ResultObject<BatchStatusRespDTO> getBatchStatus(@PathVariable String batchId) {
        try {
            log.info("查询批量发布任务状态: batchId={}", batchId);
            BatchStatusRespDTO status = batchPublishService.getBatchStatus(batchId);

            if (status == null) {
                return ResultObject.failed("任务不存在或已过期");
            }

            return ResultObject.success(status);
        } catch (Exception e) {
            log.error("查询批量发布任务状态失败", e);
            return ResultObject.failed("查询失败: " + e.getMessage());
        }
    }

    /**
     * 实体转DTO
     */
    private PublishLogRespDTO convertToDTO(PublishLog publishLog) {
        PublishLogRespDTO dto = new PublishLogRespDTO();
        dto.setId(publishLog.getId());
        dto.setAccountId(publishLog.getAccountId());
        dto.setTitle(publishLog.getTitle());
        dto.setDescription(publishLog.getDescription());
        dto.setPrice(publishLog.getPrice());
        dto.setStatus(publishLog.getStatus());
        dto.setItemUrl(publishLog.getItemUrl());
        dto.setItemId(publishLog.getItemId());
        dto.setErrorMessage(publishLog.getErrorMessage());
        dto.setResolvedAddress(publishLog.getResolvedAddress());
        dto.setScreenshot(publishLog.getScreenshot());
        dto.setCreatedTime(publishLog.getCreatedTime());
        dto.setUpdatedTime(publishLog.getUpdatedTime());
        return dto;
    }
}
