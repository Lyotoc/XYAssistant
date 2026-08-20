package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.entity.AsyncTask;
import com.feijimiao.xianyuassistant.service.AsyncTaskService;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AsyncTaskControllerTest {
    private AsyncTaskController controller; private AsyncTaskService service;
    @BeforeEach void setUp() { controller = new AsyncTaskController(); service = mock(AsyncTaskService.class); ReflectionTestUtils.setField(controller, "asyncTaskService", service); }
    @Test @DisplayName("分页查询异步任务返回服务结果") void listTasks_returnsPage() {
        Map<String,Object> page = Map.of("total", 1); when(service.listTasks("SYNC", "RUNNING", 1, 20)).thenReturn(page);
        assertSame(page, controller.listTasks("SYNC", "RUNNING", 1, 20).getData());
    }
    @Test @DisplayName("按任务编号查询返回任务详情") void getTask_returnsTask() {
        AsyncTask task = new AsyncTask(); task.setTaskId("task-1"); when(service.getTask("task-1")).thenReturn(task);
        assertSame(task, controller.getTask("task-1").getData());
    }
}
