package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.entity.XianyuKeywordReplyContent;
import com.feijimiao.xianyuassistant.entity.XianyuKeywordReplyRule;
import com.feijimiao.xianyuassistant.entity.bo.KeywordReplyRuleBO;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsConfigMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuKeywordReplyContentMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuKeywordReplyRuleMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("关键词回复服务单元测试")
class KeywordReplyServiceImplTest {

    private KeywordReplyServiceImpl keywordReplyService;
    private XianyuKeywordReplyRuleMapper ruleMapper;
    private XianyuKeywordReplyContentMapper contentMapper;
    private XianyuGoodsConfigMapper goodsConfigMapper;

    @BeforeEach
    void setUp() {
        keywordReplyService = new KeywordReplyServiceImpl();
        ruleMapper = mock(XianyuKeywordReplyRuleMapper.class);
        contentMapper = mock(XianyuKeywordReplyContentMapper.class);
        goodsConfigMapper = mock(XianyuGoodsConfigMapper.class);
        ReflectionTestUtils.setField(keywordReplyService, "ruleMapper", ruleMapper);
        ReflectionTestUtils.setField(keywordReplyService, "contentMapper", contentMapper);
        ReflectionTestUtils.setField(keywordReplyService, "goodsConfigMapper", goodsConfigMapper);
    }

    @Test
    @DisplayName("addRule新增关键词规则并持久化")
    void addRule_new_persists() {
        when(ruleMapper.selectByKeyword(10L, "g1", "包邮")).thenReturn(null);

        KeywordReplyRuleBO bo = keywordReplyService.addRule(10L, "g1", "包邮");

        assertNotNull(bo);
        assertEquals("包邮", bo.getKeyword());
        verify(ruleMapper, times(1)).insert(any(XianyuKeywordReplyRule.class));
    }

    @Test
    @DisplayName("getRules命中规则时映射为BO列表")
    void getRules_found_returnsMappedBOs() {
        XianyuKeywordReplyRule rule = new XianyuKeywordReplyRule();
        rule.setId(1L);
        rule.setXianyuAccountId(10L);
        rule.setXyGoodsId("g1");
        rule.setKeyword("包邮");
        rule.setMatchMode(1);
        rule.setIsFallback(0);
        when(ruleMapper.selectByAccountAndGoodsId(10L, "g1")).thenReturn(List.of(rule));
        XianyuKeywordReplyContent content = new XianyuKeywordReplyContent();
        content.setId(11L);
        content.setRuleId(1L);
        content.setReplyText("包邮哦");
        when(contentMapper.selectByRuleId(1L)).thenReturn(List.of(content));

        List<KeywordReplyRuleBO> result = keywordReplyService.getRules(10L, "g1");

        assertEquals(1, result.size());
        assertEquals("包邮", result.get(0).getKeyword());
        assertEquals(1, result.get(0).getContents().size());
        assertEquals("包邮哦", result.get(0).getContents().get(0).getReplyText());
    }

    @Test
    @DisplayName("getRules无规则时返回空列表")
    void getRules_empty_returnsEmpty() {
        when(ruleMapper.selectByAccountAndGoodsId(10L, "g1")).thenReturn(List.of());

        List<KeywordReplyRuleBO> result = keywordReplyService.getRules(10L, "g1");

        assertNotNull(result);
        assertTrue(result.isEmpty());
    }
}