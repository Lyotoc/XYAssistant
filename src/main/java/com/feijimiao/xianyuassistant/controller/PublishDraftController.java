package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.AiOptimizeReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.AiOptimizeRespDTO;
import com.feijimiao.xianyuassistant.controller.dto.BatchPublishDraftReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.BatchPublishDraftRespDTO;
import com.feijimiao.xianyuassistant.controller.dto.BatchSaveDraftReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.BatchSaveDraftRespDTO;
import com.feijimiao.xianyuassistant.controller.dto.BatchStatusRespDTO;
import com.feijimiao.xianyuassistant.controller.dto.PublishDraftReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.PublishDraftRespDTO;
import com.feijimiao.xianyuassistant.entity.PublishDraft;
import com.feijimiao.xianyuassistant.service.PublishDraftService;
import com.feijimiao.xianyuassistant.service.XianyuBrowserPublisher;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import com.fasterxml.jackson.core.type.TypeReference;

/**
 * 发布草稿控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/publish-draft")
@CrossOrigin(origins = "*")
public class PublishDraftController {

    @Autowired
    private PublishDraftService publishDraftService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 批量保存草稿：商品列表 -> 多草稿
     */
    @PostMapping("/batch-save")
    public ResultObject<BatchSaveDraftRespDTO> batchSaveDrafts(
            @RequestBody BatchSaveDraftReqDTO req) {
        try {
            log.info("批量保存草稿: sourceAccountId={}, goodsIds={}",
                    req.getSourceAccountId(), req.getGoodsIds());
            if (req.getSourceAccountId() == null) {
                return ResultObject.validateFailed("sourceAccountId不能为空");
            }
            if (req.getGoodsIds() == null || req.getGoodsIds().isEmpty()) {
                return ResultObject.validateFailed("goodsIds不能为空");
            }
            BatchSaveDraftRespDTO resp =
                    publishDraftService.batchSaveDrafts(req);
            return ResultObject.success(resp, resp.getMessage());
        } catch (Exception e) {
            log.error("批量保存草稿失败", e);
            return ResultObject.failed("批量保存草稿失败: " + e.getMessage());
        }
    }

    /**
     * 草稿批量发布到多个目标账号（异步执行）
     */
    @PostMapping("/batch-publish")
    public ResultObject<BatchPublishDraftRespDTO> batchPublishDrafts(
            @RequestBody BatchPublishDraftReqDTO req) {
        try {
            log.info("批量发布草稿: draftIds={}, targetAccountIds={}", req.getDraftIds(), req.getTargetAccountIds());
            if (req.getDraftIds() == null || req.getDraftIds().isEmpty()) {
                return ResultObject.validateFailed("draftIds不能为空");
            }
            if (req.getTargetAccountIds() == null || req.getTargetAccountIds().isEmpty()) {
                return ResultObject.validateFailed("targetAccountIds不能为空");
            }
            BatchPublishDraftRespDTO resp =
                    publishDraftService.batchPublishDrafts(req);
            if (resp.getBatchId() == null) {
                return ResultObject.validateFailed(resp.getMessage());
            }
            return ResultObject.success(resp, resp.getMessage());
        } catch (Exception e) {
            log.error("批量发布草稿失败", e);
            return ResultObject.failed("批量发布草稿失败: " + e.getMessage());
        }
    }

    /**
     * 查询批量发布进度
     */
    @GetMapping("/batch-progress/{batchId}")
    public ResultObject<BatchStatusRespDTO> batchProgress(
            @PathVariable String batchId) {
        try {
            BatchStatusRespDTO status =
                    publishDraftService.getBatchProgress(batchId);
            if (status == null) {
                return ResultObject.failed("批次不存在或已过期: " + batchId);
            }
            return ResultObject.success(status);
        } catch (Exception e) {
            log.error("查询批量发布进度失败", e);
            return ResultObject.failed("查询进度失败: " + e.getMessage());
        }
    }

    /**
     * AI 优化：基于当前表单原信息生成优化标题/描述与推荐售价
     */
    @PostMapping("/ai-optimize")
    public ResultObject<AiOptimizeRespDTO> aiOptimize(
            @RequestBody AiOptimizeReqDTO req) {
        try {
            log.info("AI优化发布草稿请求");
            if (req.getTitle() == null || req.getTitle().isBlank()) {
                return ResultObject.validateFailed("title不能为空");
            }
            AiOptimizeRespDTO resp =
                    publishDraftService.aiOptimize(req);
            return ResultObject.success(resp);
        } catch (Exception e) {
            log.error("AI优化失败", e);
            return ResultObject.failed("AI优化失败: " + e.getMessage());
        }
    }

    /**
     * 保存草稿
     */
    @PostMapping("/save")
    public ResultObject<Long> saveDraft(@RequestBody PublishDraftReqDTO reqDTO) {
        try {
            log.info("保存草稿: accountId={}, title={}", reqDTO.getXianyuAccountId(), reqDTO.getTitle());

            // 参数验证
            if (reqDTO.getXianyuAccountId() == null) {
                return ResultObject.validateFailed("accountId不能为空");
            }
            String specError = validateSpecGroups(reqDTO.getSpecGroups());
            if (specError != null) return ResultObject.validateFailed(specError);

            // DTO转Entity
            PublishDraft draft = new PublishDraft();
            BeanUtils.copyProperties(reqDTO, draft);

            // images: List<Map<String, String>> -> JSON字符串
            if (reqDTO.getImages() != null) {
                draft.setImages(objectMapper.writeValueAsString(reqDTO.getImages()));
            }
            if (reqDTO.getSpecGroups() != null) {
                draft.setSpecGroups(objectMapper.writeValueAsString(reqDTO.getSpecGroups()));
            }
            if (reqDTO.getAddressSnapshot() != null) {
                draft.setAddressSnapshot(objectMapper.writeValueAsString(reqDTO.getAddressSnapshot()));
            }

            // 保存草稿
            Long draftId = publishDraftService.saveDraft(draft);

            return ResultObject.success(draftId, "草稿保存成功");
        } catch (Exception e) {
            log.error("保存草稿失败", e);
            return ResultObject.failed("保存草稿失败: " + e.getMessage());
        }
    }

    /**
     * 查询草稿列表
     */
    @GetMapping("/list")
    public ResultObject<Map<String, Object>> listDrafts(
            @RequestParam Long accountId,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize) {
        try {
            log.info("查询草稿列表: accountId={}, status={}, pageNum={}, pageSize={}", accountId, status, pageNum, pageSize);

            if (accountId == null) {
                return ResultObject.validateFailed("accountId不能为空");
            }

            Map<String, Object> result = publishDraftService.listDrafts(accountId, status, pageNum, pageSize);
            @SuppressWarnings("unchecked")
            List<PublishDraft> drafts = (List<PublishDraft>) result.get("list");
            result.put("list", drafts.stream().map(this::toResponse).toList());
            return ResultObject.success(result);
        } catch (Exception e) {
            log.error("查询草稿列表失败", e);
            return ResultObject.failed("查询草稿列表失败: " + e.getMessage());
        }
    }

    /**
     * 获取草稿详情
     */
    @GetMapping("/{id}")
    public ResultObject<PublishDraftRespDTO> getDraft(@PathVariable Long id) {
        try {
            log.info("获取草稿详情: id={}", id);

            if (id == null) {
                return ResultObject.validateFailed("id不能为空");
            }

            PublishDraft draft = publishDraftService.getDraft(id);
            if (draft == null) {
                return ResultObject.failed("草稿不存在");
            }

            return ResultObject.success(toResponse(draft));
        } catch (Exception e) {
            log.error("获取草稿详情失败", e);
            return ResultObject.failed("获取草稿详情失败: " + e.getMessage());
        }
    }

    /**
     * 删除草稿
     */
    @DeleteMapping("/{id}")
    public ResultObject<Boolean> deleteDraft(@PathVariable Long id) {
        try {
            log.info("删除草稿: id={}", id);

            if (id == null) {
                return ResultObject.validateFailed("id不能为空");
            }

            boolean success = publishDraftService.deleteDraft(id);
            if (success) {
                return ResultObject.success(true, "删除成功");
            } else {
                return ResultObject.failed("删除失败，草稿不存在");
            }
        } catch (Exception e) {
            log.error("删除草稿失败", e);
            return ResultObject.failed("删除草稿失败: " + e.getMessage());
        }
    }

    /**
     * 从草稿发布到闲鱼
     */
    @PostMapping("/publish/{id}")
    public ResultObject<XianyuBrowserPublisher.PublishResult> publishFromDraft(@PathVariable Long id) {
        try {
            log.info("从草稿发布到闲鱼: id={}", id);

            if (id == null) {
                return ResultObject.validateFailed("id不能为空");
            }

            XianyuBrowserPublisher.PublishResult result = publishDraftService.publishFromDraft(id);

            if (result.isSuccess()) {
                return ResultObject.success(result, "发布成功");
            } else {
                return ResultObject.failed(result.getMessage());
            }
        } catch (Exception e) {
            log.error("从草稿发布失败", e);
            return ResultObject.failed("发布失败: " + e.getMessage());
        }
    }

    /**
     * 异步从草稿发布到闲鱼，立即返回taskId
     */
    @PostMapping("/publish-async/{id}")
    public ResultObject<String> publishFromDraftAsync(@PathVariable Long id) {
        try {
            log.info("异步从草稿发布到闲鱼: id={}", id);
            if (id == null) {
                return ResultObject.validateFailed("id不能为空");
            }
            String taskId = publishDraftService.publishFromDraftAsync(id);
            if (taskId == null) {
                return ResultObject.failed("草稿不存在");
            }
            return ResultObject.success(taskId, "任务已创建");
        } catch (Exception e) {
            log.error("异步发布失败", e);
            return ResultObject.failed("创建任务失败: " + e.getMessage());
        }
    }

    private PublishDraftRespDTO toResponse(PublishDraft draft) {
        PublishDraftRespDTO dto = new PublishDraftRespDTO();
        BeanUtils.copyProperties(draft, dto, "images", "specGroups", "addressSnapshot");
        try {
            if (draft.getImages() == null || draft.getImages().isBlank()) {
                dto.setImages(List.of());
            } else {
                dto.setImages(objectMapper.readValue(
                        draft.getImages(), new TypeReference<List<Map<String, String>>>() {}));
            }
        } catch (Exception e) {
            log.warn("草稿图片格式无效: draftId={}", draft.getId(), e);
            dto.setImages(List.of());
        }
        try {
            if (draft.getSpecGroups() == null || draft.getSpecGroups().isBlank()) {
                dto.setSpecGroups(List.of());
            } else {
                dto.setSpecGroups(objectMapper.readValue(
                        draft.getSpecGroups(), new TypeReference<List<Map<String, Object>>>() {}));
            }
        } catch (Exception e) {
            log.warn("草稿规格格式无效: draftId={}", draft.getId(), e);
            dto.setSpecGroups(List.of());
        }
        try {
            if (draft.getAddressSnapshot() != null && !draft.getAddressSnapshot().isBlank()) {
                dto.setAddressSnapshot(objectMapper.readValue(
                        draft.getAddressSnapshot(), new TypeReference<Map<String, Object>>() {}));
            }
        } catch (Exception e) {
            log.warn("草稿地址快照格式无效: draftId={}", draft.getId(), e);
        }
        return dto;
    }

    private String validateSpecGroups(List<Map<String, Object>> groups) {
        if (groups == null) return null;
        if (groups.size() > 2) return "商品规格最多两组";
        Set<String> allowed = Set.of("颜色", "尺码", "容量", "份数", "大小", "高度", "总量");
        Set<String> names = new HashSet<>();
        int imageGroups = 0;
        for (Map<String, Object> group : groups) {
            String name = String.valueOf(group.getOrDefault("name", "")).trim();
            if (!allowed.contains(name)) return "不支持的规格类型: " + name;
            if (!names.add(name)) return "规格类型不能重复";
            Object valuesObj = group.get("values");
            if (!(valuesObj instanceof List<?> values) || values.isEmpty() || values.size() > 20) return name + "规格值数量必须为1-20";
            for (Object value : values) {
                String text = String.valueOf(value).trim();
                if (text.isEmpty() || text.length() > 50) return name + "规格值不能为空且不能超过50字";
            }
            if (Boolean.TRUE.equals(group.get("imageEnabled"))) imageGroups++;
            Object imagesObj = group.get("valueImages");
            if (imagesObj instanceof List<?> images && images.size() > values.size()) return name + "规格图片数量无效";
        }
        return imageGroups > 1 ? "仅支持一组规格添加图片" : null;
    }
}
