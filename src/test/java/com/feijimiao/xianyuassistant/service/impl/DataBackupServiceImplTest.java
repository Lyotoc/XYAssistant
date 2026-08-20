package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.backup.DataBackupHandler;
import com.feijimiao.xianyuassistant.service.bo.BackupExportReqBO;
import com.feijimiao.xianyuassistant.service.bo.BackupExportRespBO;
import com.feijimiao.xianyuassistant.service.bo.BackupImportReqBO;
import com.feijimiao.xianyuassistant.service.bo.BackupImportRespBO;
import com.feijimiao.xianyuassistant.service.bo.BackupModuleRespBO;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("数据备份服务单元测试")
class DataBackupServiceImplTest {

    private DataBackupServiceImpl dataBackupService;
    private DataBackupHandler handlerA;
    private DataBackupHandler handlerB;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        dataBackupService = new DataBackupServiceImpl();
        objectMapper = new ObjectMapper();
        handlerA = mock(DataBackupHandler.class);
        when(handlerA.getModuleKey()).thenReturn("account");
        when(handlerA.getModuleName()).thenReturn("账号");
        handlerB = mock(DataBackupHandler.class);
        when(handlerB.getModuleKey()).thenReturn("goods");
        when(handlerB.getModuleName()).thenReturn("商品");

        ReflectionTestUtils.setField(dataBackupService, "handlers", List.of(handlerA, handlerB));
        ReflectionTestUtils.setField(dataBackupService, "objectMapper", objectMapper);
    }

    @Test
    @DisplayName("exportData按模块导出并序列化为JSON")
    void exportData_returnsJson() {
        when(handlerA.exportData()).thenReturn(Map.of("count", 2));
        BackupExportReqBO req = new BackupExportReqBO();
        req.setModules(List.of("account"));

        BackupExportRespBO resp = dataBackupService.exportData(req);

        assertNotNull(resp.getJsonData());
        assertTrue(resp.getJsonData().contains("\"account\""));
        assertTrue(resp.getJsonData().contains("\"exportTime\""));
        verify(handlerB, never()).exportData();
    }

    @Test
    @DisplayName("importData恢复模块并统计成功数")
    void importData_restoresModules() throws Exception {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("count", 2);
        Map<String, Object> allData = new LinkedHashMap<>();
        Map<String, Object> modules = new LinkedHashMap<>();
        modules.put("account", data);
        allData.put("modules", modules);
        BackupImportReqBO req = new BackupImportReqBO();
        req.setJsonData(objectMapper.writeValueAsString(allData));

        BackupImportRespBO resp = dataBackupService.importData(req);

        assertEquals(1, resp.getTotalCount());
        assertEquals(1, resp.getSuccessCount());
        assertTrue(resp.getFailedModules().isEmpty());
        verify(handlerA, times(1)).importData(any(), any());
    }

    @Test
    @DisplayName("getModules返回全部模块列表")
    void getModules_returnsAll() {
        List<BackupModuleRespBO> modules = dataBackupService.getModules();

        assertEquals(2, modules.size());
        assertEquals("account", modules.get(0).getModuleKey());
        assertEquals("goods", modules.get(1).getModuleKey());
    }
}