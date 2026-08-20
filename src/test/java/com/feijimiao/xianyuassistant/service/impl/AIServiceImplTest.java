package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.config.rag.DynamicAIChatClientManager;
import com.feijimiao.xianyuassistant.config.rag.DynamicVectorStoreManager;
import com.feijimiao.xianyuassistant.service.SysSettingService;
import com.feijimiao.xianyuassistant.service.bo.RAGDataRespBO;
import com.feijimiao.xianyuassistant.service.bo.RAGReplyResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Flux;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@DisplayName("AI服务单元测试")
class AIServiceImplTest {

    private AIServiceImpl aiService;
    private DynamicAIChatClientManager dynamicAIChatClientManager;
    private DynamicVectorStoreManager dynamicVectorStoreManager;
    private SysSettingService sysSettingService;
    private ChatClient chatClient;
    private VectorStore vectorStore;

    @BeforeEach
    void setUp() {
        aiService = new AIServiceImpl();
        dynamicAIChatClientManager = mock(DynamicAIChatClientManager.class);
        dynamicVectorStoreManager = mock(DynamicVectorStoreManager.class);
        sysSettingService = mock(SysSettingService.class);
        chatClient = mock(ChatClient.class);
        vectorStore = mock(VectorStore.class);

        ReflectionTestUtils.setField(aiService, "dynamicAIChatClientManager", dynamicAIChatClientManager);
        ReflectionTestUtils.setField(aiService, "dynamicVectorStoreManager", dynamicVectorStoreManager);
        ReflectionTestUtils.setField(aiService, "sysSettingService", sysSettingService);
    }

    /** 构建阻塞式 ChatClient 流式链 mock：prompt().system().user().call().content() -> reply */
    private void stubBlockingChain(String reply) {
        ChatClient.ChatClientRequestSpec req = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec call = mock(ChatClient.CallResponseSpec.class);
        when(chatClient.prompt()).thenReturn(req);
        when(req.system(anyString())).thenReturn(req);
        when(req.user(anyString())).thenReturn(req);
        when(req.call()).thenReturn(call);
        when(call.content()).thenReturn(reply);
    }

    /** 构建流式 ChatClient 链 mock：prompt().system().user().stream().content() -> flux */
    private void stubStreamingChain(Flux<String> flux) {
        ChatClient.ChatClientRequestSpec req = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.StreamResponseSpec stream = mock(ChatClient.StreamResponseSpec.class);
        when(chatClient.prompt()).thenReturn(req);
        when(req.system(anyString())).thenReturn(req);
        when(req.user(anyString())).thenReturn(req);
        when(req.stream()).thenReturn(stream);
        when(stream.content()).thenReturn(flux);
    }

    private Document doc(String id, String text, Object distance) {
        Map<String, Object> meta = new HashMap<>();
        meta.put("distance", distance);
        meta.put("goodsId", "g1");
        return new Document(text, meta);
    }

    @Test
    @DisplayName("chat未配置API时降级返回提示")
    void chatByRAG_unconfiguredApi_degrades() {
        when(dynamicAIChatClientManager.getChatClient()).thenReturn(null);

        List<String> tokens = aiService.chatByRAG("你好", "g1").collectList().block();

        assertNotNull(tokens);
        assertEquals(1, tokens.size());
        assertTrue(tokens.get(0).contains("AI服务暂未配置"));
        verifyNoInteractions(chatClient);
    }

    @Test
    @DisplayName("chat命中RAG缓存资料返回大模型回复")
    void chatByRAGWithDetails_ragHit_returnsReply() {
        when(dynamicAIChatClientManager.getChatClient()).thenReturn(chatClient);
        when(dynamicVectorStoreManager.getVectorStore()).thenReturn(vectorStore);
        when(sysSettingService.getSettingValue(anyString())).thenReturn(null);
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenReturn(List.of(doc("d1", "商品资料", 0.5)));
        stubBlockingChain("AI回复内容");

        RAGReplyResult result = aiService.chatByRAGWithDetails("多少钱", "g1");

        assertEquals("AI回复内容", result.getReplyContent());
        assertEquals(1, result.getHitDetails().size());
        assertEquals("商品资料", result.getHitDetails().get(0).getContent());
        assertEquals(0.5, result.getHitDetails().get(0).getScore());
    }

    @Test
    @DisplayName("chat未命中RAG时回退到无上下文大模型")
    void chatByRAGWithDetails_ragMiss_fallsBackToLLM() {
        when(dynamicAIChatClientManager.getChatClient()).thenReturn(chatClient);
        when(dynamicVectorStoreManager.getVectorStore()).thenReturn(vectorStore);
        when(sysSettingService.getSettingValue(anyString())).thenReturn(null);
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());
        stubBlockingChain("兜底回复");

        RAGReplyResult result = aiService.chatByRAGWithDetails("你好", "g1");

        assertEquals("兜底回复", result.getReplyContent());
        assertTrue(result.getHitDetails().isEmpty());
    }

    @Test
    @DisplayName("chat流式调用出错时发出错误事件")
    void chatByRAG_streamError_emitsErrorEvent() {
        when(dynamicAIChatClientManager.getChatClient()).thenReturn(chatClient);
        when(dynamicVectorStoreManager.getVectorStore()).thenReturn(null);
        stubStreamingChain(Flux.error(new RuntimeException("boom")));

        List<String> tokens = aiService.chatByRAG("你好", "g1").collectList().block();

        assertNotNull(tokens);
        assertEquals(1, tokens.size());
        assertTrue(tokens.get(0).startsWith("【AI服务错误】"));
        assertTrue(tokens.get(0).contains("boom"));
    }

    @Test
    @DisplayName("chat带固定资料生成回复")
    void chatByRAGWithFixedMaterial_fixedMaterial_succeeds() {
        when(dynamicAIChatClientManager.getChatClient()).thenReturn(chatClient);
        when(dynamicVectorStoreManager.getVectorStore()).thenReturn(vectorStore);
        when(sysSettingService.getSettingValue(anyString())).thenReturn(null);
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());
        stubBlockingChain("固定资料回复");

        RAGReplyResult result = aiService.chatByRAGWithFixedMaterial("怎么发", "g1", "固定资料内容", "商品详情");

        assertEquals("固定资料回复", result.getReplyContent());
    }

    @Test
    @DisplayName("addVector新增向量数据并持久化")
    void putDataToRAG_valid_persists() {
        when(dynamicVectorStoreManager.getVectorStore()).thenReturn(vectorStore);

        aiService.putDataToRAG("这是一段商品描述", "g1");

        verify(vectorStore, atLeastOnce()).add(any());
        verify(dynamicVectorStoreManager, times(1)).saveToFile();
    }

    @Test
    @DisplayName("deleteVector删除已存在向量并持久化")
    void deleteRAGDataByDocumentId_existing_removes() {
        when(dynamicVectorStoreManager.getVectorStore()).thenReturn(vectorStore);

        aiService.deleteRAGDataByDocumentId("doc-1");

        verify(vectorStore, times(1)).delete(List.of("doc-1"));
        verify(dynamicVectorStoreManager, times(1)).saveToFile();
    }

    @Test
    @DisplayName("listVectors查询结果为空返回空列表")
    void queryRAGDataBygoodsId_empty_returnsEmpty() {
        when(dynamicVectorStoreManager.getVectorStore()).thenReturn(vectorStore);
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        List<RAGDataRespBO> result = aiService.queryRAGDataBygoodsId("g1");

        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    @DisplayName("updateVector再次写入触发持久化更新")
    void putDataToRAG_secondAdd_updates() {
        when(dynamicVectorStoreManager.getVectorStore()).thenReturn(vectorStore);

        aiService.putDataToRAG("首次内容", "g1");
        aiService.putDataToRAG("更新内容", "g1");

        verify(vectorStore, atLeast(2)).add(any());
        verify(dynamicVectorStoreManager, times(2)).saveToFile();
    }

    @Test
    @DisplayName("searchVector命中资料返回映射列表")
    void queryRAGDataBygoodsId_matchFound_returnsList() {
        when(dynamicVectorStoreManager.getVectorStore()).thenReturn(vectorStore);
        Map<String, Object> meta = new HashMap<>();
        meta.put("createTime", "2026-04-21");
        Document d = new Document("商品资料", meta);
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(d));

        List<RAGDataRespBO> result = aiService.queryRAGDataBygoodsId("g1");

        assertEquals(1, result.size());
        assertEquals("g1", result.get(0).getGoodsID());
        assertEquals("商品资料", result.get(0).getContent());
    }
}