package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.controller.dto.QuickPhraseDTO;
import com.feijimiao.xianyuassistant.controller.dto.QuickPhraseReqDTO;
import com.feijimiao.xianyuassistant.entity.XianyuQuickPhrase;
import com.feijimiao.xianyuassistant.mapper.XianyuQuickPhraseMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("快捷短语服务单元测试")
class QuickPhraseServiceImplTest {

    private QuickPhraseServiceImpl quickPhraseService;
    private XianyuQuickPhraseMapper quickPhraseMapper;

    @BeforeEach
    void setUp() {
        quickPhraseService = new QuickPhraseServiceImpl();
        quickPhraseMapper = mock(XianyuQuickPhraseMapper.class);
        ReflectionTestUtils.setField(quickPhraseService, "quickPhraseMapper", quickPhraseMapper);
    }

    @Test
    @DisplayName("创建快捷短语合法输入持久化成功")
    void createQuickPhrase_validInput_persists() {
        QuickPhraseReqDTO req = new QuickPhraseReqDTO();
        req.setAccountId(10L);
        req.setContent("亲，在的哦");
        req.setCategory("greeting");

        ResultObject<QuickPhraseDTO> result = quickPhraseService.createQuickPhrase(req);

        assertEquals(200, result.getCode());
        assertEquals("亲，在的哦", result.getData().getContent());
        verify(quickPhraseMapper, times(1)).insert(any(XianyuQuickPhrase.class));
    }

    @Test
    @DisplayName("获取快捷短语列表返回映射结果")
    void getQuickPhrases_returnsList() {
        XianyuQuickPhrase phrase = new XianyuQuickPhrase();
        phrase.setId(1L);
        phrase.setAccountId(10L);
        phrase.setContent("你好");
        when(quickPhraseMapper.findByAccountId(10L)).thenReturn(List.of(phrase));

        ResultObject<List<QuickPhraseDTO>> result = quickPhraseService.getQuickPhrases(10L, null);

        assertEquals(200, result.getCode());
        assertEquals(1, result.getData().size());
        assertEquals("你好", result.getData().get(0).getContent());
    }

    @Test
    @DisplayName("删除快捷短语存在时执行删除")
    void deleteQuickPhrase_existing_deletes() {
        when(quickPhraseMapper.findById(5L)).thenReturn(new XianyuQuickPhrase());

        ResultObject<Boolean> result = quickPhraseService.deleteQuickPhrase(5L);

        assertEquals(200, result.getCode());
        assertTrue(result.getData());
        verify(quickPhraseMapper, times(1)).deleteById(5L);
    }
}