package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.*;
import com.feijimiao.xianyuassistant.entity.*;
import com.feijimiao.xianyuassistant.mapper.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/monitor/result")
@CrossOrigin(origins = "*")
public class MonitorResultController {

    @Autowired
    private MonitorItemMapper itemMapper;

    @Autowired
    private MonitorPriceHistoryMapper priceHistoryMapper;

    @GetMapping("/list")
    public ResultObject<MonitorResultListRespDTO> listResults(
            @RequestParam(required = false) Long taskId,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean processed,
            @RequestParam(required = false) Boolean priceDropped,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        try {
            int offset = (page - 1) * size;
            List<MonitorItem> items;

            if (taskId != null) {
                items = itemMapper.findLatestByTaskId(taskId, offset, size);
            } else if (categoryId != null) {
                items = itemMapper.findLatestByCategoryId(categoryId, offset, size);
            } else {
                items = itemMapper.findLatestAll(offset, size);
            }

            List<MonitorItemRespDTO> records = new ArrayList<>();
            for (MonitorItem item : items) {
                MonitorItemRespDTO dto = new MonitorItemRespDTO();
                dto.setId(item.getId());
                dto.setTaskId(item.getTaskId());
                dto.setItemId(item.getItemId());
                dto.setTitle(item.getTitle());
                dto.setPrice(item.getPrice());
                dto.setLastPrice(item.getLastPrice());
                dto.setPriceChanged(item.getPriceChanged());
                dto.setSellerId(item.getSellerId());
                dto.setSellerName(item.getSellerName());
                dto.setSellerCredit(item.getSellerCredit());
                dto.setImageUrl(item.getImageUrl());
                dto.setItemUrl(item.getItemUrl());
                dto.setPublishTime(item.getPublishTime());
                dto.setFirstSeenAt(item.getFirstSeenAt());
                dto.setLastSeenAt(item.getLastSeenAt());
                dto.setProcessed(item.getProcessed());
                dto.setFilterPassed(item.getFilterPassed());
                records.add(dto);
            }

            int total;
            if (taskId != null) total = itemMapper.countDistinctByTaskId(taskId);
            else if (categoryId != null) total = itemMapper.countDistinctByCategoryId(categoryId);
            else total = itemMapper.countDistinctAll();

            MonitorResultListRespDTO resp = new MonitorResultListRespDTO();
            resp.setRecords(records);
            resp.setTotal(total);
            resp.setPage(page);
            resp.setSize(size);
            return ResultObject.success(resp);
        } catch (Exception e) {
            log.error("查询监控结果失败", e);
            return ResultObject.failed("查询监控结果失败: " + e.getMessage());
        }
    }

    @PostMapping("/{id}/processed")
    public ResultObject<Void> markProcessed(@PathVariable Long id) {
        try {
            MonitorItem item = itemMapper.findById(id);
            if (item != null) {
                item.setProcessed(1);
                itemMapper.update(item);
            }
            return ResultObject.success(null);
        } catch (Exception e) {
            log.error("标记已处理失败", e);
            return ResultObject.failed("标记已处理失败: " + e.getMessage());
        }
    }

    @PostMapping("/batch-processed")
    public ResultObject<Void> batchMarkProcessed(@RequestBody List<Long> ids) {
        try {
            for (Long id : ids) {
                MonitorItem item = itemMapper.findById(id);
                if (item != null) {
                    item.setProcessed(1);
                    itemMapper.update(item);
                }
            }
            return ResultObject.success(null);
        } catch (Exception e) {
            log.error("批量标记已处理失败", e);
            return ResultObject.failed("批量标记已处理失败: " + e.getMessage());
        }
    }

    @GetMapping("/price-trend/{itemId}")
    public ResultObject<List<PriceHistoryDTO>> getPriceTrend(@PathVariable String itemId) {
        try {
            List<MonitorPriceHistory> historyList = priceHistoryMapper.findByItemId(itemId);
            List<PriceHistoryDTO> dtoList = new ArrayList<>();
            for (MonitorPriceHistory h : historyList) {
                PriceHistoryDTO dto = new PriceHistoryDTO();
                dto.setId(h.getId());
                dto.setOldPrice(h.getOldPrice());
                dto.setNewPrice(h.getNewPrice());
                dto.setRecordedAt(h.getRecordedAt());
                dtoList.add(dto);
            }
            return ResultObject.success(dtoList);
        } catch (Exception e) {
            log.error("查询价格趋势失败", e);
            return ResultObject.failed("查询价格趋势失败: " + e.getMessage());
        }
    }
}
