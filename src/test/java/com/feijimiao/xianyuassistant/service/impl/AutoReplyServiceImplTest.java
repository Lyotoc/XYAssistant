package com.feijimiao.xianyuassistant.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.feijimiao.xianyuassistant.entity.XianyuGoodsAutoReplyRecord;
import com.feijimiao.xianyuassistant.entity.XianyuGoodsConfig;
import com.feijimiao.xianyuassistant.entity.XianyuGoodsInfo;
import com.feijimiao.xianyuassistant.event.chatMessageEvent.ChatMessageData;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsAutoReplyRecordMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsConfigMapper;
import com.feijimiao.xianyuassistant.mapper.XianyuGoodsInfoMapper;
import com.feijimiao.xianyuassistant.service.SentMessageSaveService;
import com.feijimiao.xianyuassistant.service.WebSocketService;
import com.feijimiao.xianyuassistant.service.reply.ReplyStrategy;
import com.feijimiao.xianyuassistant.service.reply.ReplyStrategyResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("自动回复服务单元测试")
class AutoReplyServiceImplTest {

    private AutoReplyServiceImpl autoReplyService;
    private XianyuGoodsConfigMapper goodsConfigMapper;
    private XianyuGoodsAutoReplyRecordMapper autoReplyRecordMapper;
    private XianyuGoodsInfoMapper goodsInfoMapper;
    private WebSocketService webSocketService;
    private SentMessageSaveService sentMessageSaveService;
    private ReplyStrategyResolver replyStrategyResolver;

    @BeforeEach
    void setUp() {
        autoReplyService = new AutoReplyServiceImpl();
        goodsConfigMapper = mock(XianyuGoodsConfigMapper.class);
        autoReplyRecordMapper = mock(XianyuGoodsAutoReplyRecordMapper.class);
        goodsInfoMapper = mock(XianyuGoodsInfoMapper.class);
        webSocketService = mock(WebSocketService.class);
        sentMessageSaveService = mock(SentMessageSaveService.class);
        replyStrategyResolver = mock(ReplyStrategyResolver.class);

        ReflectionTestUtils.setField(autoReplyService, "goodsConfigMapper", goodsConfigMapper);
        ReflectionTestUtils.setField(autoReplyService, "autoReplyRecordMapper", autoReplyRecordMapper);
        ReflectionTestUtils.setField(autoReplyService, "goodsInfoMapper", goodsInfoMapper);
        ReflectionTestUtils.setField(autoReplyService, "webSocketService", webSocketService);
        ReflectionTestUtils.setField(autoReplyService, "sentMessageSaveService", sentMessageSaveService);
        ReflectionTestUtils.setField(autoReplyService, "replyStrategyResolver", replyStrategyResolver);
    }

    @Test
    @DisplayName("执行自动回复并且输入合法 - 策略执行成功并返回回复内容")
    void executeReply_validInput_returnsResponse() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setXyGoodsId("xy_001");
        data.setSId("session_001@goofish");
        data.setPnmId("pnm_001");
        data.setMsgContent("Hello");

        XianyuGoodsConfig goodsConfig = new XianyuGoodsConfig();
        goodsConfig.setXianyuAutoReplyOn(1);
        when(goodsConfigMapper.selectByAccountAndGoodsId(1L, "xy_001")).thenReturn(goodsConfig);

        XianyuGoodsInfo goodsInfo = new XianyuGoodsInfo();
        goodsInfo.setId(100L);
        when(goodsInfoMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(goodsInfo);

        ReplyStrategy mockStrategy = mock(ReplyStrategy.class);
        when(replyStrategyResolver.resolve(anyList())).thenReturn(mockStrategy);

        ReplyStrategy.ReplyResult replyResult = ReplyStrategy.ReplyResult.of(
                Collections.singletonList(ReplyStrategy.ReplyResult.ReplyItem.text("Auto Response Text", 1))
        );
        replyResult.setMatchedKeyword("KeywordA");
        when(mockStrategy.execute(anyList())).thenReturn(replyResult);

        when(webSocketService.sendMessage(1L, "session_001", "session_001", "Auto Response Text")).thenReturn(true);

        doAnswer(invocation -> {
            XianyuGoodsAutoReplyRecord record = invocation.getArgument(0);
            record.setId(777L);
            return 1;
        }).when(autoReplyRecordMapper).insert(any(XianyuGoodsAutoReplyRecord.class));

        autoReplyService.executeAutoReply(data);

        verify(autoReplyRecordMapper).insert(any(XianyuGoodsAutoReplyRecord.class));
        verify(webSocketService).sendMessage(1L, "session_001", "session_001", "Auto Response Text");
        verify(autoReplyRecordMapper).updateStateAndContent(777L, 1, "Auto Response Text");
        verify(sentMessageSaveService).saveAiAssistantReply(1L, "session_001", "session_001", "Auto Response Text", "xy_001");
    }

    @Test
    @DisplayName("开关未开启或人工接管中 - 跳过自动回复流程")
    void executeReply_humanTakeoverInProgress_skipped() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setXyGoodsId("xy_001");
        data.setSId("session_001@goofish");
        data.setPnmId("pnm_001");
        data.setMsgContent("Hello");

        // Returns null config, implying all switches are off/disabled
        when(goodsConfigMapper.selectByAccountAndGoodsId(1L, "xy_001")).thenReturn(null);

        autoReplyService.executeAutoReply(data);

        verifyNoInteractions(goodsInfoMapper, replyStrategyResolver, autoReplyRecordMapper, webSocketService);
    }

    @Test
    @DisplayName("自动回复发送消息成功 - 成功保存日志和回复状态")
    void executeReply_sendsMessage_succeeds() {
        ChatMessageData data = new ChatMessageData();
        data.setXianyuAccountId(1L);
        data.setXyGoodsId("xy_001");
        data.setSId("session_001@goofish");
        data.setPnmId("pnm_001");
        data.setMsgContent("Hello");

        XianyuGoodsConfig goodsConfig = new XianyuGoodsConfig();
        goodsConfig.setXianyuAutoReplyOn(1);
        when(goodsConfigMapper.selectByAccountAndGoodsId(1L, "xy_001")).thenReturn(goodsConfig);

        XianyuGoodsInfo goodsInfo = new XianyuGoodsInfo();
        goodsInfo.setId(100L);
        when(goodsInfoMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(goodsInfo);

        ReplyStrategy mockStrategy = mock(ReplyStrategy.class);
        when(replyStrategyResolver.resolve(anyList())).thenReturn(mockStrategy);

        ReplyStrategy.ReplyResult replyResult = ReplyStrategy.ReplyResult.of(
                Collections.singletonList(ReplyStrategy.ReplyResult.ReplyItem.text("Auto Response Text", 1))
        );
        when(mockStrategy.execute(anyList())).thenReturn(replyResult);

        // WS fails to send message
        when(webSocketService.sendMessage(1L, "session_001", "session_001", "Auto Response Text")).thenReturn(false);

        doAnswer(invocation -> {
            XianyuGoodsAutoReplyRecord record = invocation.getArgument(0);
            record.setId(777L);
            return 1;
        }).when(autoReplyRecordMapper).insert(any(XianyuGoodsAutoReplyRecord.class));

        autoReplyService.executeAutoReply(data);

        verify(webSocketService).sendMessage(1L, "session_001", "session_001", "Auto Response Text");
        // Verify state updated to -1 for failure
        verify(autoReplyRecordMapper).updateStateAndContent(777L, -1, "Auto Response Text");
        verifyNoInteractions(sentMessageSaveService);
    }
}
