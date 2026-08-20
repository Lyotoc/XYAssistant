package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.MonitorTaskReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.MonitorTaskRespDTO;
import com.feijimiao.xianyuassistant.entity.MonitorCategory;
import com.feijimiao.xianyuassistant.entity.MonitorTask;
import com.feijimiao.xianyuassistant.mapper.MonitorCategoryMapper;
import com.feijimiao.xianyuassistant.mapper.MonitorTaskMapper;
import com.feijimiao.xianyuassistant.service.MonitorTaskService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class MonitorTaskServiceImpl implements MonitorTaskService {

    @Autowired
    private MonitorTaskMapper taskMapper;

    @Autowired
    private MonitorCategoryMapper categoryMapper;

    @Override
    public ResultObject<Long> saveTask(MonitorTaskReqDTO reqDTO) {
        try {
            if (reqDTO.getKeyword() == null || reqDTO.getKeyword().trim().isEmpty()) {
                return ResultObject.validateFailed("关键词不能为空");
            }
            if (reqDTO.getAccountId() == null) {
                return ResultObject.validateFailed("请选择采集账号");
            }

            MonitorTask task = new MonitorTask();
            BeanUtils.copyProperties(reqDTO, task);

            if (reqDTO.getId() != null && reqDTO.getId() > 0) {
                task.setId(reqDTO.getId());
                taskMapper.update(task);
                return ResultObject.success(task.getId());
            } else {
                taskMapper.insert(task);
                return ResultObject.success(task.getId());
            }
        } catch (Exception e) {
            log.error("保存监控任务失败", e);
            return ResultObject.failed("保存监控任务失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<Boolean> deleteTask(Long id) {
        try {
            taskMapper.deleteById(id);
            return ResultObject.success(true);
        } catch (Exception e) {
            log.error("删除监控任务失败", e);
            return ResultObject.failed("删除监控任务失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<?> listTasks(Long accountId, Long categoryId, Boolean enabled, int page, int size) {
        try {
            List<MonitorTask> tasks;
            if (categoryId != null) {
                tasks = taskMapper.findByCategoryId(categoryId);
            } else if (enabled != null) {
                tasks = taskMapper.findByEnabled(enabled ? 1 : 0);
            } else {
                tasks = taskMapper.findAll();
            }

            List<MonitorTaskRespDTO> dtoList = new ArrayList<>();
            for (MonitorTask t : tasks) {
                MonitorTaskRespDTO dto = new MonitorTaskRespDTO();
                BeanUtils.copyProperties(t, dto);
                if (t.getCategoryId() != null) {
                    MonitorCategory cat = categoryMapper.findById(t.getCategoryId());
                    if (cat != null) dto.setCategoryName(cat.getName());
                }
                dtoList.add(dto);
            }

            Map<String, Object> result = new HashMap<>();
            result.put("list", dtoList);
            result.put("total", dtoList.size());
            return ResultObject.success(result);
        } catch (Exception e) {
            log.error("查询监控任务列表失败", e);
            return ResultObject.failed("查询监控任务列表失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<Boolean> toggleTask(Long id, Boolean enabled) {
        try {
            MonitorTask task = taskMapper.findById(id);
            if (task == null) return ResultObject.validateFailed("任务不存在");
            task.setEnabled(enabled ? 1 : 0);
            taskMapper.update(task);
            return ResultObject.success(true);
        } catch (Exception e) {
            log.error("启停监控任务失败", e);
            return ResultObject.failed("启停监控任务失败: " + e.getMessage());
        }
    }

    @Override
    public ResultObject<?> getTask(Long id) {
        try {
            MonitorTask task = taskMapper.findById(id);
            if (task == null) return ResultObject.validateFailed("任务不存在");
            MonitorTaskRespDTO dto = new MonitorTaskRespDTO();
            BeanUtils.copyProperties(task, dto);
            return ResultObject.success(dto);
        } catch (Exception e) {
            log.error("查询监控任务失败", e);
            return ResultObject.failed("查询监控任务失败: " + e.getMessage());
        }
    }
}
