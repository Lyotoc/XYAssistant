package com.feijimiao.xianyuassistant.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.PublishAddressReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.PublishAddressRespDTO;
import com.feijimiao.xianyuassistant.controller.dto.XianyuPoiAddressRespDTO;
import com.feijimiao.xianyuassistant.entity.PublishAddress;
import com.feijimiao.xianyuassistant.service.PublishAddressService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 发布地址池控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/publish/addresses")
@CrossOrigin(origins = "*")
public class PublishAddressController {

    @Autowired
    private PublishAddressService publishAddressService;

    /** 获取闲鱼账号在发布页使用的常用/附近 POI 地址。 */
    @GetMapping("/remote")
    public ResultObject<List<XianyuPoiAddressRespDTO>> remote(@RequestParam Long accountId) {
        try {
            return ResultObject.success(publishAddressService.listRemoteAddresses(accountId));
        } catch (Exception e) {
            log.error("查询闲鱼发布地址失败: accountId={}", accountId, e);
            return ResultObject.failed("查询闲鱼发布地址失败: " + e.getMessage());
        }
    }

    /**
     * 创建地址
     */
    @PostMapping
    public ResultObject<PublishAddressRespDTO> create(@RequestBody PublishAddressReqDTO reqDTO) {
        try {
            log.info("创建发布地址: name={}", reqDTO.getName());

            PublishAddress address = new PublishAddress();
            address.setName(reqDTO.getName());
            address.setSearchKeyword(reqDTO.getSearchKeyword());
            address.setAccountId(reqDTO.getAccountId());
            address.setWeight(reqDTO.getWeight() != null ? reqDTO.getWeight() : 1);
            address.setSortOrder(reqDTO.getSortOrder() != null ? reqDTO.getSortOrder() : 100);
            address.setIsEnabled(reqDTO.getIsEnabled() != null ? reqDTO.getIsEnabled() : true);
            address.setRemark(reqDTO.getRemark());

            PublishAddress created = publishAddressService.createAddress(address);
            return ResultObject.success(convertToDTO(created));
        } catch (Exception e) {
            log.error("创建发布地址失败", e);
            return ResultObject.failed("创建失败: " + e.getMessage());
        }
    }

    /**
     * 查询地址列表
     */
    @GetMapping
    public ResultObject<IPage<PublishAddressRespDTO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        try {
            log.info("查询发布地址列表: keyword={}, page={}, pageSize={}", keyword, page, pageSize);
            IPage<PublishAddress> addressPage = publishAddressService.listAddresses(keyword, page, pageSize);

            // 转换为 DTO
            IPage<PublishAddressRespDTO> respPage = addressPage.convert(this::convertToDTO);
            return ResultObject.success(respPage);
        } catch (Exception e) {
            log.error("查询发布地址列表失败", e);
            return ResultObject.failed("查询失败: " + e.getMessage());
        }
    }

    /**
     * 更新地址
     */
    @PutMapping("/{id}")
    public ResultObject<PublishAddressRespDTO> update(@PathVariable Long id, @RequestBody PublishAddressReqDTO reqDTO) {
        try {
            log.info("更新发布地址: id={}", id);

            PublishAddress address = new PublishAddress();
            address.setName(reqDTO.getName());
            address.setSearchKeyword(reqDTO.getSearchKeyword());
            address.setAccountId(reqDTO.getAccountId());
            address.setWeight(reqDTO.getWeight());
            address.setSortOrder(reqDTO.getSortOrder());
            address.setIsEnabled(reqDTO.getIsEnabled());
            address.setRemark(reqDTO.getRemark());

            PublishAddress updated = publishAddressService.updateAddress(id, address);
            return ResultObject.success(convertToDTO(updated));
        } catch (Exception e) {
            log.error("更新发布地址失败: id={}", id, e);
            return ResultObject.failed("更新失败: " + e.getMessage());
        }
    }

    /**
     * 批量删除地址
     */
    @DeleteMapping
    public ResultObject<Void> batchDelete(@RequestBody List<Long> ids) {
        try {
            log.info("批量删除发布地址: ids={}", ids);
            publishAddressService.batchDelete(ids);
            return ResultObject.success(null);
        } catch (Exception e) {
            log.error("批量删除发布地址失败", e);
            return ResultObject.failed("删除失败: " + e.getMessage());
        }
    }

    /**
     * 更新地址启用状态
     */
    @PutMapping("/{id}/status")
    public ResultObject<Void> updateStatus(@PathVariable Long id, @RequestParam boolean enabled) {
        try {
            log.info("更新发布地址状态: id={}, enabled={}", id, enabled);
            publishAddressService.updateStatus(id, enabled);
            return ResultObject.success(null);
        } catch (Exception e) {
            log.error("更新发布地址状态失败: id={}", id, e);
            return ResultObject.failed("更新失败: " + e.getMessage());
        }
    }

    /**
     * 实体转DTO
     */
    private PublishAddressRespDTO convertToDTO(PublishAddress address) {
        PublishAddressRespDTO dto = new PublishAddressRespDTO();
        dto.setId(address.getId());
        dto.setName(address.getName());
        dto.setSearchKeyword(address.getSearchKeyword());
        dto.setAccountId(address.getAccountId());
        dto.setWeight(address.getWeight());
        dto.setSortOrder(address.getSortOrder());
        dto.setIsEnabled(address.getIsEnabled());
        dto.setUseCount(address.getUseCount());
        dto.setLastUsedAt(address.getLastUsedAt());
        dto.setRemark(address.getRemark());
        dto.setCreatedTime(address.getCreatedTime());
        dto.setUpdatedTime(address.getUpdatedTime());
        return dto;
    }
}
