package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.entity.AsyncTask;
import com.feijimiao.xianyuassistant.mapper.AsyncTaskMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("异步任务服务单元测试")
class AsyncTaskServiceImplTest {

    private AsyncTaskServiceImpl asyncTaskService;
    private AsyncTaskMapper asyncTaskMapper;

    @BeforeEach
    void setUp() {
        asyncTaskService = new AsyncTaskServiceImpl();
        asyncTaskMapper = mock(AsyncTaskMapper.class);
        ReflectionTestUtils.setField(asyncTaskService, "asyncTaskMapper", asyncTaskMapper);
    }

    @Test
    @DisplayName("createTask创建并持久化任务")
    void createTask_persists() {
        when(asyncTaskMapper.insert(any(AsyncTask.class))).thenReturn(1);

        AsyncTask task = asyncTaskService.createTask("batch_publish", "批量发布", 7L, 5);

        assertNotNull(task.getTaskId());
        assertEquals("batch_publish", task.getTaskType());
        assertEquals(5, task.getTotal());
        assertEquals(5, task.getPendingCount());
        assertEquals("running", task.getStatus());
        verify(asyncTaskMapper, times(1)).insert(any(AsyncTask.class));
    }

    @Test
    @DisplayName("completeTask将任务标记为已完成")
    void completeTask_marksCompleted() {
        AsyncTask task = new AsyncTask();
        task.setTaskId("t1");
        task.setStatus("running");
        task.setPendingCount(3);
        when(asyncTaskMapper.selectOne(any())).thenReturn(task);

        asyncTaskService.completeTask("t1");

        assertEquals("completed", task.getStatus());
        assertEquals(0, task.getPendingCount());
        verify(asyncTaskMapper, times(1)).updateById(task);
    }

    @Test
    @DisplayName("getTask按taskId查询返回任务")
    void getTask_returnsTask() {
        AsyncTask task = new AsyncTask();
        task.setTaskId("t2");
        task.setTaskName("查询的");
        when(asyncTaskMapper.selectOne(any())).thenReturn(task);

        AsyncTask result = asyncTaskService.getTask("t2");

        assertNotNull(result);
        assertEquals("t2", result.getTaskId());
    }
}