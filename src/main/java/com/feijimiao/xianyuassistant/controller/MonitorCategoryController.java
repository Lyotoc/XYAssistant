package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.MonitorCategoryReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.MonitorCategoryRespDTO;
import com.feijimiao.xianyuassistant.entity.MonitorCategory;
import com.feijimiao.xianyuassistant.mapper.MonitorCategoryMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/monitor/category")
@CrossOrigin(origins = "*")
public class MonitorCategoryController {

    @Autowired
    private MonitorCategoryMapper categoryMapper;

    @PostMapping("/save")
    public ResultObject<Long> saveCategory(@RequestBody MonitorCategoryReqDTO reqDTO) {
        try {
            if (reqDTO.getName() == null || reqDTO.getName().trim().isEmpty()) {
                return ResultObject.validateFailed("分类名称不能为空");
            }
            MonitorCategory cat = new MonitorCategory();
            BeanUtils.copyProperties(reqDTO, cat);
            if (reqDTO.getId() != null && reqDTO.getId() > 0) {
                cat.setId(reqDTO.getId());
                categoryMapper.update(cat);
                return ResultObject.success(cat.getId());
            } else {
                categoryMapper.insert(cat);
                return ResultObject.success(cat.getId());
            }
        } catch (Exception e) {
            log.error("保存分类失败", e);
            return ResultObject.failed("保存分类失败: " + e.getMessage());
        }
    }

    @DeleteMapping("/{id}")
    public ResultObject<Boolean> deleteCategory(@PathVariable Long id) {
        try {
            categoryMapper.deleteById(id);
            return ResultObject.success(true);
        } catch (Exception e) {
            log.error("删除分类失败", e);
            return ResultObject.failed("删除分类失败: " + e.getMessage());
        }
    }

    @GetMapping("/list")
    public ResultObject<List<MonitorCategoryRespDTO>> listCategories() {
        try {
            List<MonitorCategory> list = categoryMapper.findAll();
            List<MonitorCategoryRespDTO> dtoList = new ArrayList<>();
            for (MonitorCategory c : list) {
                MonitorCategoryRespDTO dto = new MonitorCategoryRespDTO();
                BeanUtils.copyProperties(c, dto);
                dtoList.add(dto);
            }
            return ResultObject.success(dtoList);
        } catch (Exception e) {
            log.error("查询分类列表失败", e);
            return ResultObject.failed("查询分类列表失败: " + e.getMessage());
        }
    }
}
