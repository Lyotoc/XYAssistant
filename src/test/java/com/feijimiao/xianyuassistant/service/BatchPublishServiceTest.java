package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.controller.dto.BatchStatusRespDTO;
import com.feijimiao.xianyuassistant.entity.AsyncTask;
import com.feijimiao.xianyuassistant.entity.OpportunityProduct;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BatchPublishServiceTest {

    @Test
    void missingCookieMarksEveryMaterialFailed() {
        BatchPublishService service = new BatchPublishService();
        AccountService accountService = mock(AccountService.class);
        AsyncTaskService asyncTaskService = mock(AsyncTaskService.class);
        AsyncTask task = new AsyncTask();
        task.setTaskId("batch-1");
        when(asyncTaskService.createTask(anyString(), anyString(), isNull(), anyInt())).thenReturn(task);
        when(accountService.getCookieByAccountId(7L)).thenReturn(null);
        ReflectionTestUtils.setField(service, "accountService", accountService);
        ReflectionTestUtils.setField(service, "asyncTaskService", asyncTaskService);

        String batchId = service.createBatchTask(List.of(7L), List.of(11L, 12L));
        OpportunityProduct first = new OpportunityProduct();
        first.setId(11L);
        OpportunityProduct second = new OpportunityProduct();
        second.setId(12L);
        service.executeBatch(batchId, List.of(7L), List.of(first, second));

        BatchStatusRespDTO status = service.getBatchStatus(batchId);
        assertEquals("completed", status.getStatus());
        assertEquals(2, status.getFailedCount());
        assertEquals(0, status.getPendingCount());
        assertEquals(2, status.getAccountStatuses().get("7").getFailedCount());
    }
}
