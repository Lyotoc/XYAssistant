package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.entity.XianyuOperationLog;
import com.feijimiao.xianyuassistant.mapper.XianyuOperationLogMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@DisplayName("操作日志服务单元测试")
class OperationLogServiceImplTest {

    private OperationLogServiceImpl operationLogService;
    private XianyuOperationLogMapper operationLogMapper;

    @BeforeEach
    void setUp() {
        operationLogService = new OperationLogServiceImpl();
        operationLogMapper = mock(XianyuOperationLogMapper.class);
        ReflectionTestUtils.setField(operationLogService, "operationLogMapper", operationLogMapper);
    }

    @Test
    @DisplayName("log记录操作日志并持久化")
    void log_record_persists() {
        operationLogService.log(7L, "LOGIN", "账号登录", 1);

        verify(operationLogMapper, times(1)).insert(any(XianyuOperationLog.class));
    }

    @Test
    @DisplayName("queryLogs返回分页结果")
    void queryLogs_returnsPagedResult() {
        XianyuOperationLog log1 = new XianyuOperationLog();
        log1.setId(1L);
        log1.setOperationType("LOGIN");
        when(operationLogMapper.selectByPage(eq(7L), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(List.of(log1));
        when(operationLogMapper.countByCondition(eq(7L), any(), any(), any())).thenReturn(1);

        Map<String, Object> result = operationLogService.queryLogs(7L, "LOGIN", null, null, 1, 20);

        assertNotNull(result);
        assertEquals(1, ((List<?>) result.get("logs")).size());
        assertEquals(1, result.get("total"));
        assertEquals(1, result.get("totalPages"));
    }

    @Test
    @DisplayName("deleteOldLogs删除指定天数前的日志")
    void deleteOldLogs_deletesOld() {
        when(operationLogMapper.delete(any())).thenReturn(8);

        int deleted = operationLogService.deleteOldLogs(30);

        assertEquals(8, deleted);
        verify(operationLogMapper, times(1)).delete(any());
    }
}