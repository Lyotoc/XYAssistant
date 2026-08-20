package com.feijimiao.xianyuassistant.controller;
import com.feijimiao.xianyuassistant.common.ResultObject; import com.feijimiao.xianyuassistant.controller.dto.*; import com.feijimiao.xianyuassistant.service.NotificationService; import org.junit.jupiter.api.*; import org.springframework.test.util.ReflectionTestUtils; import java.util.List; import static org.junit.jupiter.api.Assertions.*; import static org.mockito.Mockito.*;
@DisplayName("通知控制器单元测试") class NotificationControllerTest {NotificationController c;NotificationService s;@BeforeEach void setup(){c=new NotificationController();s=mock(NotificationService.class);ReflectionTestUtils.setField(c,"notificationService",s);}
 @Test @DisplayName("查询事件配置返回列表") void listEvents_returns(){when(s.getEventConfigs()).thenReturn(ResultObject.success(List.of(new EventConfigDTO())));assertEquals(1,c.getEventConfigs().getData().size());}
 @Test @DisplayName("切换启用状态调用更新") void toggleEnabled_updates(){var r=new EventConfigReqDTO();when(s.saveEventConfig(r)).thenReturn(ResultObject.success(null));assertEquals(200,c.saveEventConfig(r).getCode());verify(s).saveEventConfig(r);}
 @Test @DisplayName("发送测试通知成功") void sendTestNotification_succeeds(){when(s.testChannel(3L)).thenReturn(ResultObject.success(true));assertTrue(c.testChannel(3L).getData());}
}
