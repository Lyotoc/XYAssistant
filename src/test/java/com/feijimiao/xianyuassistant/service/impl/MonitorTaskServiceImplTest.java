package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.controller.dto.MonitorTaskReqDTO;
import com.feijimiao.xianyuassistant.mapper.MonitorCategoryMapper;
import com.feijimiao.xianyuassistant.mapper.MonitorTaskMapper;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("监控任务服务单元测试")
class MonitorTaskServiceImplTest {
    MonitorTaskServiceImpl service; MonitorTaskMapper mapper;
    @BeforeEach void setUp(){ service=new MonitorTaskServiceImpl(); mapper=mock(MonitorTaskMapper.class); ReflectionTestUtils.setField(service,"taskMapper",mapper); ReflectionTestUtils.setField(service,"categoryMapper",mock(MonitorCategoryMapper.class)); }
    private MonitorTaskReqDTO req(){ var r=new MonitorTaskReqDTO(); r.setKeyword("显卡"); r.setAccountId(1L); return r; }
    @Test @DisplayName("创建合法任务并持久化") void createTask_valid_persists(){ doAnswer(i->{i.<com.feijimiao.xianyuassistant.entity.MonitorTask>getArgument(0).setId(9L);return 1;}).when(mapper).insert(any()); assertEquals(9L,service.saveTask(req()).getData()); verify(mapper).insert(any()); }
    @Test @DisplayName("更新已有任务") void updateTask_existing_updates(){ var r=req();r.setId(9L); assertEquals(9L,service.saveTask(r).getData()); verify(mapper).update(argThat(t->t.getId()==9L)); }
    @Test @DisplayName("删除任务调用持久层") void deleteTask_cascades(){ assertTrue(service.deleteTask(9L).getData()); verify(mapper).deleteById(9L); }
}
