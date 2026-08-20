package com.feijimiao.xianyuassistant.service.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.feijimiao.xianyuassistant.controller.dto.AiOptimizeReqDTO;
import com.feijimiao.xianyuassistant.controller.dto.AiOptimizeRespDTO;
import com.feijimiao.xianyuassistant.entity.PublishDraft;
import com.feijimiao.xianyuassistant.mapper.PublishDraftMapper;
import com.feijimiao.xianyuassistant.service.AccountService;
import com.feijimiao.xianyuassistant.service.SysSettingService;
import com.feijimiao.xianyuassistant.service.XianyuBrowserPublisher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PublishDraftServiceImplTest {

    @Test
    void buildsApiItemDataWithAddressSnapshotAndIgnoresLegacyCondition() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();
        PublishDraft draft = new PublishDraft();
        draft.setImages("[]");
        draft.setTitle("测试");
        draft.setPrice(12.0);
        draft.setConditionName("99新");
        draft.setAddressSnapshot("{\"poi\":\"深圳北站\",\"poiId\":\"B02\",\"latitude\":\"22.6\",\"longitude\":\"114.0\"}");

        Map<String, Object> itemData = service.buildItemDataFromDraft(draft);

        assertTrue(itemData.get("addressSnapshot") instanceof Map);
        assertTrue(!itemData.containsKey("condition"));
    }

    @Test
    void parsesRemoteAndUploadDirectoryImages() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();
        ReflectionTestUtils.setField(service, "publishImageUploadDir", "uploads/publish");

        List<String> images = service.parseImageUrls("""
                [
                  {"type":"url","value":"https://example.com/a.jpg"},
                  {"type":"local","value":"uploads/publish/2026/06/30/b.jpg"}
                ]
                """);

        assertEquals("https://example.com/a.jpg", images.get(0));
        assertEquals(Path.of("uploads/publish/2026/06/30/b.jpg").toAbsolutePath().toUri().toString(),
                images.get(1));
    }

    @Test
    void rejectsLocalFilesOutsideConfiguredUploadDirectory() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();
        ReflectionTestUtils.setField(service, "publishImageUploadDir", "uploads/publish");

        List<String> images = service.parseImageUrls(
                "[{\"type\":\"local\",\"value\":\"uploads/private/secret.jpg\"}]");

        assertTrue(images.isEmpty());
    }

    @Test
    void extractsJsonAfterReasoningBlock() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();

        String json = service.extractAiJson("""
                <think>先分析商品卖点和价格区间。</think>
                ```json
                {"rewrittenTitle":"优化标题","recommendedPrice":19.9}
                ```
                """);

        assertEquals("{\"rewrittenTitle\":\"优化标题\",\"recommendedPrice\":19.9}", json);
    }

    @Test
    void extractsJsonSurroundedByExplanatoryText() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();

        String json = service.extractAiJson(
                "优化结果如下：\n{\"rewrittenTitle\":\"优化标题\"}\n请确认");

        assertEquals("{\"rewrittenTitle\":\"优化标题\"}", json);
    }

    @Test
    void aiPromptUsesOriginalPriceWithoutExposingImageUrlAsAnalyzedContent() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();
        AiOptimizeReqDTO req = new AiOptimizeReqDTO();
        req.setTitle("测试商品");
        req.setOriginalPrice(299.0);
        req.setConditionName("轻微使用痕迹");
        req.setImageUrls(List.of("https://example.com/private-image-token.jpg"));

        String prompt = service.buildAiOptimizePrompt(req);

        assertTrue(prompt.contains("\"originalPrice\":299.0"));
        assertTrue(prompt.contains("\"condition\":\"轻微使用痕迹\""));
        assertTrue(prompt.contains("\"imageProvided\":true"));
        assertTrue(!prompt.contains("private-image-token"));
        assertTrue(prompt.contains("不得声称已经看过或分析图片"));
        assertTrue(prompt.contains("品牌/品类 + 型号/规格 + 核心属性 + 使用场景"));
        assertTrue(prompt.contains("\"priceConfidence\":\"low\""));
    }

    @Test
    void imagePromptAllowsOnlyVisibleFacts() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();
        AiOptimizeReqDTO req = new AiOptimizeReqDTO();
        req.setTitle("测试商品");
        req.setImageUrls(List.of("https://img.example.com/a.png"));

        String prompt = service.buildAiOptimizePrompt(req, true);

        assertTrue(prompt.contains("\"imageAttached\":true"));
        assertTrue(prompt.contains("图片中明确可见的品类、颜色、外形和配件"));
        assertTrue(prompt.contains("不得仅凭图片推断品牌型号、真伪、功能、成色或隐藏瑕疵"));
    }

    @Test
    void imageAnalysisSettingDefaultsOffAndAcceptsExplicitEnable() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();
        SysSettingService settingService = mock(SysSettingService.class);
        ReflectionTestUtils.setField(service, "sysSettingService", settingService);

        assertTrue(!service.isImageAnalysisEnabled());

        when(settingService.getSettingValue("ai_image_analysis_enabled")).thenReturn("1");
        assertTrue(service.isImageAnalysisEnabled());
    }

    @Test
    void resolvesOnlyRemoteHttpImageForMultimodalInput() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();
        AiOptimizeReqDTO req = new AiOptimizeReqDTO();
        req.setImageUrls(List.of(
                "/uploads/publish/local.jpg",
                "https://img.example.com/item.png?token=secret"));

        PublishDraftServiceImpl.ImageInput input = service.resolveImageInput(req).orElseThrow();

        assertEquals("image/png", input.mimeType().toString());
        assertEquals("https", input.url().getProtocol());

        req.setImageUrls(List.of("https://user:password@example.com/item.jpg"));
        assertTrue(service.resolveImageInput(req).isEmpty());
    }

    @Test
    void resolvesLocalImageOnlyInsideConfiguredUploadDirectory(@TempDir Path uploadDir) throws Exception {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();
        ReflectionTestUtils.setField(service, "publishImageUploadDir", uploadDir.toString());
        Path image = uploadDir.resolve("item.webp");
        Files.write(image, new byte[]{1, 2, 3});
        AiOptimizeReqDTO req = new AiOptimizeReqDTO();
        req.setImageUrls(List.of(image.toString()));

        PublishDraftServiceImpl.ImageInput input = service.resolveImageInput(req).orElseThrow();

        assertEquals("image/webp", input.mimeType().toString());
        assertTrue(input.url() == null);
        assertTrue(input.resource().exists());

        req.setImageUrls(List.of(uploadDir.resolve("../outside.jpg").normalize().toString()));
        assertTrue(service.resolveImageInput(req).isEmpty());
    }

    @Test
    void fallbackUsesOriginalPriceAndReportsDegradedState() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();
        AiOptimizeReqDTO req = new AiOptimizeReqDTO();
        req.setTitle("很长的商品标题".repeat(8));
        req.setOriginalPrice(200.0);
        req.setImageUrls(List.of("https://example.com/a.jpg"));

        AiOptimizeRespDTO resp = service.buildFallbackAiOptimize(req, "AI不可用");

        assertTrue(resp.isFallback());
        assertTrue(!resp.isImageAnalyzed());
        assertEquals("low", resp.getPriceConfidence());
        assertTrue(resp.getMissingPriceFactors().contains("同款实时成交数据"));
        assertEquals("AI不可用", resp.getNotice());
        assertEquals(190.0, resp.getRecommendedPrice());
        assertEquals(160.0, resp.getMinPrice());
        assertEquals(240.0, resp.getMaxPrice());
        assertTrue(resp.getRewrittenTitle().length() <= 30);
        assertTrue(resp.getRewrittenDesc().length() <= 200);
    }

    @Test
    void normalizesAiTextLimitsAndInvalidPriceRange() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();
        AiOptimizeReqDTO req = new AiOptimizeReqDTO();
        req.setTitle("原标题");
        req.setDescription("原描述");
        req.setPrice(100.0);

        AiOptimizeRespDTO resp = new AiOptimizeRespDTO();
        resp.setRewrittenTitle("标题".repeat(20));
        resp.setRewrittenDesc("描述".repeat(120));
        resp.setSummary("分析".repeat(50));
        resp.setPriceReason("理由".repeat(30));
        resp.setRecommendedPrice(-1.0);
        resp.setMinPrice(500.0);
        resp.setMaxPrice(10.0);

        service.normalizeAiOptimizeResponse(resp, req);

        assertTrue(resp.getRewrittenTitle().length() <= 30);
        assertTrue(resp.getRewrittenDesc().length() <= 200);
        assertTrue(resp.getSummary().length() <= 80);
        assertTrue(resp.getPriceReason().length() <= 50);
        assertEquals(100.0, resp.getRecommendedPrice());
        assertTrue(resp.getMinPrice() <= resp.getRecommendedPrice());
        assertTrue(resp.getMaxPrice() >= resp.getRecommendedPrice());
    }

    @Test
    void limitsPriceMovementAndDerivesConfidenceFromAvailableFacts() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();
        AiOptimizeReqDTO req = new AiOptimizeReqDTO();
        req.setTitle("索尼 WH-1000XM5 头戴耳机");
        req.setDescription("索尼头戴式降噪耳机，型号 WH-1000XM5，配充电线。");
        req.setPrice(1500.0);
        req.setCategoryName("耳机");
        req.setBrand("索尼");
        req.setConditionName("九成新");

        AiOptimizeRespDTO resp = new AiOptimizeRespDTO();
        resp.setRewrittenTitle(req.getTitle());
        resp.setRewrittenDesc(req.getDescription());
        resp.setRecommendedPrice(9999.0);
        resp.setMinPrice(1.0);
        resp.setMaxPrice(99999.0);
        resp.setPriceConfidence("high");

        service.normalizeAiOptimizeResponse(resp, req);

        assertEquals(1650.0, resp.getRecommendedPrice());
        assertEquals(1050.0, resp.getMinPrice());
        assertEquals(1950.0, resp.getMaxPrice());
        assertEquals("medium", resp.getPriceConfidence());
        assertEquals(List.of("同款实时成交数据"), resp.getMissingPriceFactors());
    }

    @Test
    void validatePublishCookieRejectsMissingLoginFields() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();
        AccountService accountService = mock(AccountService.class);
        ReflectionTestUtils.setField(service, "accountService", accountService);

        when(accountService.getCookieByAccountId(3L)).thenReturn("only=foo");
        String err = ReflectionTestUtils.invokeMethod(service, "validatePublishCookie", 3L);
        assertTrue(err != null && err.contains("关键登录字段"));

        when(accountService.getCookieByAccountId(3L))
                .thenReturn("_m_h5_tk=abc_1; unb=100; cookie2=x");
        assertNull(ReflectionTestUtils.invokeMethod(service, "validatePublishCookie", 3L));
    }

    @Test
    void publishFromDraftFailsFastWhenCookieInvalidAndKeepsDraftRetryable() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();
        PublishDraftMapper mapper = mock(PublishDraftMapper.class);
        AccountService accountService = mock(AccountService.class);
        XianyuBrowserPublisher publisher = mock(XianyuBrowserPublisher.class);
        ReflectionTestUtils.setField(service, "publishDraftMapper", mapper);
        ReflectionTestUtils.setField(service, "accountService", accountService);
        ReflectionTestUtils.setField(service, "xianyuBrowserPublisher", publisher);

        PublishDraft draft = new PublishDraft();
        draft.setId(12L);
        draft.setTitle("测试");
        draft.setXianyuAccountId(3L);
        draft.setStatus(0);
        when(mapper.selectById(12L)).thenReturn(draft);
        when(accountService.getCookieByAccountId(3L)).thenReturn(null);

        XianyuBrowserPublisher.PublishResult result = service.publishFromDraft(12L);

        assertFalse(result.isSuccess());
        assertTrue(result.getMessage().contains("Cookie"));
        verify(publisher, never()).publishItemFull(any(), any(), any());
        verify(mapper).update(isNull(), any(UpdateWrapper.class));
        assertEquals(0, draft.getStatus());
        assertTrue(draft.getErrorMessage() != null && draft.getErrorMessage().contains("Cookie"));
    }

    @Test
    void markDraftFailedWritesErrorAndKeepsStatusDraft() {
        PublishDraftServiceImpl service = new PublishDraftServiceImpl();
        PublishDraftMapper mapper = mock(PublishDraftMapper.class);
        ReflectionTestUtils.setField(service, "publishDraftMapper", mapper);

        PublishDraft draft = new PublishDraft();
        draft.setId(9L);
        draft.setStatus(1);

        XianyuBrowserPublisher.PublishResult result =
                ReflectionTestUtils.invokeMethod(service, "markDraftFailed", draft, "上传触发验证码");

        assertFalse(result.isSuccess());
        assertEquals("上传触发验证码", result.getMessage());
        assertEquals(0, draft.getStatus());
        assertEquals("上传触发验证码", draft.getErrorMessage());
        ArgumentCaptor<UpdateWrapper<PublishDraft>> captor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(mapper).update(isNull(), captor.capture());
    }
}
