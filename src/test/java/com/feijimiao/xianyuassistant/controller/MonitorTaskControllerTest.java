package com.feijimiao.xianyuassistant.controller;
import com.feijimiao.xianyuassistant.common.ResultObject; import com.feijimiao.xianyuassistant.controller.dto.MonitorTaskReqDTO; import com.feijimiao.xianyuassistant.service.MonitorTaskService; import org.junit.jupiter.api.*; import org.springframework.test.util.ReflectionTestUtils; import java.util.Map; import static org.junit.jupiter.api.Assertions.*; import static org.mockito.Mockito.*;
@DisplayName("监控任务控制器单元测试") class MonitorTaskControllerTest { MonitorTaskController c; MonitorTaskService s; @BeforeEach void setup(){c=new MonitorTaskController();s=mock(MonitorTaskService.class);ReflectionTestUtils.setField(c,"monitorTaskService",s);}
 @Test @DisplayName("分页查询任务返回结果") void listTasks_paged_returns(){ResultObject<?> expected=ResultObject.success(Map.of("list",java.util.List.of()));doReturn(expected).when(s).listTasks(null,null,null,1,20);assertSame(expected,c.listTasks(null,null,null,1,20));}
 @Test @DisplayName("创建合法任务返回成功") void createTask_valid_returns(){var r=new MonitorTaskReqDTO();when(s.saveTask(r)).thenReturn(ResultObject.success(8L));assertEquals(8L,c.saveTask(r).getData());}
}
