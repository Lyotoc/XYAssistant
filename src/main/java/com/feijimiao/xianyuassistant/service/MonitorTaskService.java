package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.MonitorTaskReqDTO;

public interface MonitorTaskService {
    ResultObject<Long> saveTask(MonitorTaskReqDTO reqDTO);
    ResultObject<Boolean> deleteTask(Long id);
    ResultObject<?> listTasks(Long accountId, Long categoryId, Boolean enabled, int page, int size);
    ResultObject<Boolean> toggleTask(Long id, Boolean enabled);
    ResultObject<?> getTask(Long id);
}
