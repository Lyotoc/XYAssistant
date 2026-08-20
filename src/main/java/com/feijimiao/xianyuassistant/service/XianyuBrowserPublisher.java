package com.feijimiao.xianyuassistant.service;

import com.feijimiao.xianyuassistant.config.PlaywrightManager;
import com.feijimiao.xianyuassistant.entity.PublishLog;
import com.feijimiao.xianyuassistant.exception.CaptchaRequiredException;
import com.microsoft.playwright.*;
import com.microsoft.playwright.options.Cookie;
import com.microsoft.playwright.options.SameSiteAttribute;
import com.microsoft.playwright.options.ScreenshotType;
import com.microsoft.playwright.options.WaitUntilState;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import jakarta.annotation.PreDestroy;

/**
 * 闲鱼浏览器自动化发布器
 * 使用 Playwright 实现商品发布，替代 MTOP API 方案
 */
@Slf4j
@Service
public class XianyuBrowserPublisher {

    @Autowired
    private PlaywrightManager playwrightManager;

    @Autowired
    private PublishLogService publishLogService;

    @Autowired
    private PublishAddressService publishAddressService;

    @Autowired
    private XianyuApiPublisher xianyuApiPublisher;

    @Value("${xianyu.publish.mode:api-first}")
    private String publishMode;

    private static final String PUBLISH_URL = "https://www.goofish.com/publish?spm=a21ybx.item.sidebar.1.297e3da6aDZAmV";
    private static final String HOME_URL = "https://www.goofish.com";
    private static final String LOGIN_URL = "https://login.taobao.com/member/login.jhtml";
    private static final String DEFAULT_ADDRESS = "南京";

    private static final long NAVIGATION_TIMEOUT = 60000;
    private static final long ACTION_TIMEOUT = 30000;
    private static final long REACT_RENDER_TIMEOUT = 30000;
    private static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;
    private static final DateTimeFormatter SCREENSHOT_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter SCREENSHOT_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    /**
     * 发布结果
     */
    @Data
    public static class PublishResult {
        private boolean success;
        private String message;
        private String errorCode;
        private String itemUrl;
        private String itemId;
        private String screenshot;

        public static PublishResult success(String itemUrl, String itemId) {
            PublishResult r = new PublishResult();
            r.setSuccess(true);
            r.setMessage("发布成功");
            r.setItemUrl(itemUrl);
            r.setItemId(itemId);
            return r;
        }

        public static PublishResult failed(String message) {
            return failedWithCode("PUBLISH_FAILED", message);
        }

        public static PublishResult failedWithCode(String errorCode, String message) {
            PublishResult r = new PublishResult();
            r.setSuccess(false);
            r.setErrorCode(errorCode);
            r.setMessage(message);
            return r;
        }

        public static PublishResult failed(String message, String screenshot) {
            PublishResult r = new PublishResult();
            r.setSuccess(false);
            r.setErrorCode("PUBLISH_FAILED");
            r.setMessage(message);
            r.setScreenshot(screenshot);
            return r;
        }
    }

    /**
     * 进度回调接口，用于异步任务报告进度
     */
    public interface ProgressCallback {
        void onProgress(String step, int successInc, int failedInc, String resultData, String errorMessage);
        void onComplete(String resultData);
        void onFailed(String errorMessage);
    }

    /**
     * Playwright 对象由该线程独占，避免多个 Spring @Async 线程交叉访问同一个浏览器实例。
     */
    private final ExecutorService publishExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "xianyu-publisher");
        thread.setDaemon(true);
        return thread;
    });

    private PublishResult runSerialized(Supplier<PublishResult> action) {
        if (Thread.currentThread().getName().equals("xianyu-publisher")) {
            return action.get();
        }
        try {
            return publishExecutor.submit(action::get).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return PublishResult.failedWithCode("PUBLISH_INTERRUPTED", "发布任务已中断");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            return PublishResult.failedWithCode("PUBLISH_FAILED", "发布失败: " + cause.getMessage());
        }
    }

    @PreDestroy
    public void shutdownPublisher() {
        publishExecutor.shutdown();
        try {
            if (!publishExecutor.awaitTermination(30, TimeUnit.SECONDS)) {
                publishExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            publishExecutor.shutdownNow();
        }
    }

    /**
     * 发布商品到闲鱼
     *
     * @param itemData 商品数据：images(List<String>), title, description, price(Double), address(String)
     * @param cookieStr Cookie字符串
     * @param accountId 账号ID
     * @return 发布结果
     */
    public PublishResult publishItem(Map<String, Object> itemData, String cookieStr, Long accountId) {
        return publishWithApiFirst(itemData, cookieStr, accountId, false);
    }

    /**
     * 发布商品到闲鱼（异步版本，支持进度回调）
     */
    public void publishItemAsync(Map<String, Object> itemData, String cookieStr, Long accountId, ProgressCallback callback) {
        try {
            PublishResult result = publishItem(itemData, cookieStr, accountId);
            if (callback != null) {
                if (result.isSuccess()) {
                    callback.onComplete(result.getItemUrl());
                } else {
                    callback.onFailed(result.getMessage());
                }
            }
        } catch (Exception e) {
            if (callback != null) callback.onFailed(e.getMessage());
        }
    }

    private PublishResult publishItemWithCallback(Map<String, Object> itemData, String cookieStr, Long accountId, ProgressCallback callback) {
        BrowserContext context = null;
        Page page = null;
        List<Path> tempImagePaths = new ArrayList<>();
        String screenshot = null;
        PublishLog publishLog = null;

        try {
            // 1. 创建 BrowserContext + Page + 注入反检测
            String title = (String) itemData.get("title");
            log.info("[发布开始] accountId={}, title={}", accountId, title);

            // 创建发布日志
            publishLog = publishLogService.createLog(accountId, title, "publishing");
            validateItemData(itemData, cookieStr, false);

            context = initBrowserContext();
            page = context.newPage();
            addAntiDetectionScripts(page);

            // 2. 注入 Cookie
            injectCookies(context, cookieStr);

            // 3. 三步导航
            navigateToPublish(page);

            // 4. 检测登录状态
            checkLoginStatus(page);

            // 5. 等待 React 渲染
            waitForReactRender(page);

            // 6. 检测滑块验证码
            detectCaptcha(page);

            // 7. 下载图片到临时文件
            log.info("开始下载图片...");
            @SuppressWarnings("unchecked")
            List<String> imageUrls = (List<String>) itemData.get("images");
            if (imageUrls == null || imageUrls.isEmpty()) {
                throw new RuntimeException("商品图片列表为空");
            }
            List<String> failedImages = new ArrayList<>();
            for (String url : imageUrls) {
                try {
                    Path tempPath = downloadImage(url);
                    tempImagePaths.add(tempPath);
                } catch (Exception e) {
                    log.warn("下载图片失败: {}", url, e);
                    failedImages.add(url);
                }
            }
            if (tempImagePaths.isEmpty()) {
                throw new RuntimeException("没有成功下载任何图片，请检查图片URL: " +
                        String.join(", ", failedImages));
            }
            if (!failedImages.isEmpty()) {
                log.warn("部分图片下载失败: {}", failedImages);
            }

            // 8. 上传图片
            uploadImages(page, tempImagePaths);

            // 9. 等待图片上传 + 分类自动识别 (5秒)
            log.info("等待图片上传和分类自动识别...");
            page.waitForTimeout(5000);

            // 10. 填写标题+描述
            String description = (String) itemData.get("description");
            fillDescription(page, title, description);

            // 11. 等待闲鱼根据主图和描述自动识别分类
            page.waitForTimeout(3000);
            waitForAutoCategory(page);

            // 12. 填写商品规格（可选，最多两组）
            fillSpecGroups(page, itemData.get("specGroups"));

            // 13. 输入价格
            Object priceObj = itemData.get("price");
            double price = 0;
            if (priceObj instanceof Number) {
                price = ((Number) priceObj).doubleValue();
            } else if (priceObj instanceof String) {
                try {
                    price = Double.parseDouble((String) priceObj);
                } catch (NumberFormatException e) {
                    log.warn("价格格式无效: {}", priceObj);
                }
            }
            fillPrice(page, price);

            // 14. 跳过服务选择 (3秒)
            page.waitForTimeout(3000);

            // 15. 设置包邮
            setFreeShipping(page);

            // 16. 设置宝贝所在地（必须步骤）
            String address = (String) itemData.get("address");
            if (address == null || address.isBlank()) {
                // 从地址池获取地址
                address = publishAddressService.resolveAddress(accountId);
            }
            if (address == null || address.isBlank()) {
                throw new RuntimeException("未获取到可用的宝贝所在地");
            }
            setItemAddress(page, address);

            // 更新日志地址信息
            if (publishLog != null) {
                publishLogService.updateLogAddress(publishLog.getId(), address);
            }

            // 17. 点击发布 + 等待结果
            PublishResult result = clickPublish(page);

            // 18. 截图保存
            screenshot = result.isSuccess()
                    ? captureScreenshot(page)
                    : captureFailureScreenshot(page, accountId);
            result.setScreenshot(screenshot);

            // 更新发布日志
            if (publishLog != null) {
                if (result.isSuccess()) {
                    publishLogService.updateLog(publishLog.getId(), "success", result.getItemUrl(), result.getItemId(), null, null);
                } else {
                    publishLogService.updateLog(publishLog.getId(), "failed", null, null, result.getMessage(), screenshot);
                }
            }

            log.info("[发布结束] success={}, message={}", result.isSuccess(), result.getMessage());
            return result;

        } catch (Exception e) {
            log.error("Playwright发布失败", e);
            // 异常时也截图
            if (page != null) {
                screenshot = captureFailureScreenshot(page, accountId);
            }
            // 更新发布日志
            if (publishLog != null) {
                publishLogService.updateLog(publishLog.getId(), "failed", null, null, e.getMessage(), screenshot);
            }
            PublishResult failed = PublishResult.failedWithCode(classifyError(e), "发布失败: " + e.getMessage());
            failed.setScreenshot(screenshot);
            return failed;
        } finally {
            cleanupTempFiles(tempImagePaths);
            if (context != null) {
                try {
                    context.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    /**
     * 初始化 BrowserContext（含反检测配置）
     */
    private BrowserContext initBrowserContext() {
        return playwrightManager.createContext();
    }

    /**
     * 注入 Cookie 到多个域名
     */
    private void injectCookies(BrowserContext context, String cookieStr) {
        List<Cookie> cookies = new ArrayList<>();
        String[] parts = cookieStr.split(";\\s*");

        for (String part : parts) {
            part = part.trim();
            if (part.contains("=")) {
                String[] kv = part.split("=", 2);
                String name = kv[0].trim();
                String value = kv[1].trim();

                if (name.isEmpty() || value.isEmpty()) {
                    continue;
                }

                // 注入到多个域名
                for (String domain : List.of(".goofish.com", ".taobao.com", ".alipay.com")) {
                    cookies.add(new Cookie(name, value)
                            .setDomain(domain)
                            .setPath("/")
                            .setHttpOnly(true)
                            .setSecure(true)
                            .setSameSite(SameSiteAttribute.LAX));
                }
            }
        }

        context.addCookies(cookies);
        log.info("已注入 {} 个 Cookie（覆盖多个域名）", cookies.size());
    }

    /**
     * 注入反检测 JS
     */
    private void addAntiDetectionScripts(Page page) {
        page.addInitScript(
            """
            // 隐藏 webdriver 标志
            Object.defineProperty(navigator, 'webdriver', { get: () => undefined });
            
            // 伪造 plugins
            Object.defineProperty(navigator, 'plugins', {
                get: () => [1, 2, 3, 4, 5]
            });
            
            // 伪造 languages
            Object.defineProperty(navigator, 'languages', {
                get: () => ['zh-CN', 'zh', 'en']
            });
            
            // 注入 window.chrome
            window.chrome = {
                runtime: {},
                loadTimes: function() {},
                csi: function() {},
                app: {}
            };
            
            // 修改 permissions
            const originalQuery = window.navigator.permissions.query;
            window.navigator.permissions.query = (parameters) => (
                parameters.name === 'notifications' ?
                    Promise.resolve({ state: Notification.permission }) :
                    originalQuery(parameters)
            );
            """
        );
        log.info("已注入反检测脚本");
    }

    /**
     * 三步导航：首页 → 登录页 → 发布页
     */
    private void navigateToPublish(Page page) {
        // 步骤1: 先访问闲鱼首页，触发 Cookie 初始化
        log.info("[步骤1] 访问闲鱼首页，触发Cookie初始化...");
        page.navigate(HOME_URL,
                new Page.NavigateOptions().setWaitUntil(WaitUntilState.NETWORKIDLE).setTimeout(NAVIGATION_TIMEOUT));
        page.waitForTimeout(1000);

        // 步骤2: 访问登录页面
        log.info("[步骤2] 访问登录页面...");
        page.navigate(LOGIN_URL,
                new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED).setTimeout(NAVIGATION_TIMEOUT));
        page.waitForTimeout(1000);

        // 步骤3: 访问发布页面
        log.info("[步骤3] 访问发布页面: {}", PUBLISH_URL);
        page.navigate(PUBLISH_URL,
                new Page.NavigateOptions().setWaitUntil(WaitUntilState.NETWORKIDLE).setTimeout(NAVIGATION_TIMEOUT));
        page.waitForTimeout(3000);

        log.info("页面已加载，当前URL: {}", page.url());
    }

    /**
     * 检测登录状态
     */
    private void checkLoginStatus(Page page) {
        log.info("开始检测登录状态...");
        String currentUrl = page.url();
        log.info("当前URL: {}", currentUrl);

        // 检查 URL 是否跳转到登录页
        if (currentUrl.contains("login") || currentUrl.contains("auth")) {
            throw new RuntimeException("Cookie已失效，页面跳转到登录页");
        }

        // 检查页面内容
        String pageText = "";
        try {
            pageText = (String) page.evaluate("() => document.body.innerText");
        } catch (Exception e) {
            log.warn("获取页面内容失败: {}", e.getMessage());
        }

        if (pageText.contains("登录后可以") ||
                (pageText.contains("立即登录") && !pageText.contains("扫码登录"))) {
            throw new RuntimeException("Cookie已失效，页面显示未登录状态");
        }

        // 检查是否是发布页面
        if (!pageText.contains("添加首图") && !pageText.contains("宝贝图片")) {
            log.info("等待React渲染发布页面...");
            page.waitForTimeout(5000);
            try {
                pageText = (String) page.evaluate("() => document.body.innerText");
            } catch (Exception e) {
                log.warn("获取页面内容失败: {}", e.getMessage());
            }

            if (!pageText.contains("添加首图") && !pageText.contains("宝贝图片")) {
                log.warn("页面内容: {}", pageText.substring(0, Math.min(500, pageText.length())));
                throw new RuntimeException("页面可能不是发布页面，或者Cookie无效");
            }
        }

        log.info("登录状态正常");
    }

    /**
     * 等待 React 渲染
     */
    private void waitForReactRender(Page page) {
        log.info("等待React应用渲染表单元素...");

        try {
            // 等待 input/button/textarea 出现
            page.waitForFunction(
                    "() => document.querySelectorAll('input, button, textarea').length > 0",
                    new Page.WaitForFunctionOptions().setTimeout(REACT_RENDER_TIMEOUT));
        } catch (Exception e) {
            log.warn("等待React渲染超时，尝试继续...");
        }

        log.info("React应用渲染完成");
    }

    /**
     * 检测滑块验证码
     */
    private void detectCaptcha(Page page) {
        log.info("检测滑块验证码...");
        String[] captchaSelectors = {".nc-container", "#nc_1_n1z", ".captcha-container", ".slide-captcha"};
        for (String selector : captchaSelectors) {
            try {
                ElementHandle captcha = page.querySelector(selector);
                if (captcha != null && captcha.isVisible()) {
                    log.warn("检测到滑块验证码: {}，需要通过验证才能继续", selector);
                    throw new CaptchaRequiredException(page.url());
                }
            } catch (CaptchaRequiredException e) {
                throw e;
            } catch (Exception ignored) {
            }
        }
        String bodyText = "";
        try {
            bodyText = page.locator("body").innerText();
        } catch (Exception ignored) {
        }
        if (bodyText.contains("滑动验证") || bodyText.contains("请完成验证")) {
            throw new CaptchaRequiredException(page.url());
        }
        log.info("未检测到滑块验证码");
    }

    /**
     * 下载图片到临时文件（支持HTTP URL和本地file://路径）
     */
    private Path downloadImage(String imageUrl) throws IOException, InterruptedException {
        log.info("开始下载图片: {}", imageUrl);

        // 根据URL推断文件后缀
        String ext = ".jpg"; // 默认后缀
        if (imageUrl.contains(".png")) {
            ext = ".png";
        } else if (imageUrl.contains(".webp")) {
            ext = ".webp";
        } else if (imageUrl.contains(".gif")) {
            ext = ".gif";
        } else if (imageUrl.contains(".bmp")) {
            ext = ".bmp";
        }

        // 处理本地文件（file://协议）
        if (imageUrl.startsWith("file://")) {
            String localPath = imageUrl.substring(7);
            Path sourcePath = Path.of(localPath);
            if (!Files.exists(sourcePath)) {
                throw new IOException("本地图片文件不存在: " + localPath);
            }
            // 复制到临时文件
            Path tempFile = Files.createTempFile("xianyu_img_", ext);
            Files.copy(sourcePath, tempFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            log.info("本地图片复制完成: {} -> {}", localPath, tempFile);
            return tempFile;
        }

        // 处理HTTP/HTTPS URL
        Path tempFile = Files.createTempFile("xianyu_img_", ext);
        log.info("临时文件路径: {}", tempFile);

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(imageUrl))
                .timeout(Duration.ofSeconds(60))
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .GET()
                .build();

        log.info("发送HTTP请求下载图片...");
        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        log.info("HTTP响应状态码: {}", response.statusCode());

        if (response.statusCode() != 200) {
            throw new IOException("下载图片失败，HTTP状态码: " + response.statusCode());
        }
        String contentType = response.headers().firstValue("Content-Type").orElse("");
        if (!contentType.isBlank() && !contentType.toLowerCase().startsWith("image/")) {
            throw new IOException("远程地址返回的不是图片: " + contentType);
        }
        long contentLength = response.headers().firstValueAsLong("Content-Length").orElse(-1);
        if (contentLength > MAX_IMAGE_BYTES) {
            throw new IOException("图片大小不能超过10MB");
        }

        try (InputStream is = response.body()) {
            byte[] bytes = is.readNBytes((int) MAX_IMAGE_BYTES + 1);
            if (bytes.length > MAX_IMAGE_BYTES) {
                throw new IOException("图片大小不能超过10MB");
            }
            Files.write(tempFile, bytes);
            log.info("图片下载完成: {} -> {} ({}字节)", imageUrl, tempFile, bytes.length);
        }

        return tempFile;
    }

    /**
     * 上传图片
     */
    private void uploadImages(Page page, List<Path> imagePaths) {
        int uploadedCount = 0;

        for (int i = 0; i < imagePaths.size(); i++) {
            Path imagePath = imagePaths.get(i);
            log.info("上传第 {}/{} 张图片: {}", i + 1, imagePaths.size(), imagePath);

            if (!Files.exists(imagePath)) {
                log.warn("图片文件不存在: {}", imagePath);
                continue;
            }

            try {
                int beforeCount = page.locator(
                        "img[src^='blob:'], [class*='upload'] img, [class*='image-list'] img").count();
                // 找到 file input
                Locator fileInput = page.locator("input[type='file']").first();
                fileInput.setInputFiles(imagePath);
                log.info("已选择图片 {}", i + 1);

                // 闲鱼上传组件的预览 DOM 会随版本变化，不能把特定 img 选择器
                // 当成唯一成功条件。setInputFiles 成功后等待组件处理，再检测明确错误。
                page.waitForTimeout(5000);
                String uploadError = findVisibleUploadError(page);
                if (uploadError != null) {
                    throw new RuntimeException(uploadError);
                }

                int afterCount = page.locator(
                        "img[src^='blob:'], [class*='upload'] img, [class*='image-list'] img").count();
                if (afterCount <= beforeCount) {
                    log.warn("图片 {} 未匹配到预览节点（上传组件DOM可能已更新），继续后续表单校验", i + 1);
                }
                uploadedCount++;
                log.info("图片 {} 上传完成", i + 1);

                // 多张图片时点击"添加"按钮继续上传
                if (i < imagePaths.size() - 1) {
                    page.waitForTimeout(2000);
                    try {
                        Locator addBtn = page.locator("span:has-text('添加'), div:has-text('添加')").first();
                        if (addBtn.isVisible()) {
                            addBtn.click();
                            page.waitForTimeout(1000);
                        }
                    } catch (Exception e) {
                        log.warn("点击添加按钮失败，尝试继续", e);
                    }
                }
            } catch (Exception e) {
                throw new RuntimeException("第" + (i + 1) + "张图片上传失败: " + e.getMessage(), e);
            }
        }

        if (uploadedCount == 0) {
            throw new RuntimeException("没有成功上传任何图片");
        }

        log.info("共上传 {}/{} 张图片", uploadedCount, imagePaths.size());
    }

    private String findVisibleUploadError(Page page) {
        String[] errorTexts = {
                "上传失败", "图片格式不支持", "不支持该图片格式", "图片大小超过", "图片上传异常"
        };
        for (String errorText : errorTexts) {
            Locator matches = page.getByText(errorText);
            for (int i = 0; i < matches.count(); i++) {
                if (matches.nth(i).isVisible()) {
                    return errorText;
                }
            }
        }
        return null;
    }

    /**
     * 填写标题+描述
     */
    private void fillDescription(Page page, String title, String description) {
        log.info("填写标题和描述...");

        String content = title;
        if (description != null && !description.isEmpty()) {
            content = title + "\n\n" + description;
        }

        // 查找描述框
        String[] descSelectors = {
                "div[data-placeholder*='描述']",
                "div[contenteditable='true']",
                "div[class*='editor']",
                "div[role='textbox']"
        };

        for (String selector : descSelectors) {
            try {
                Locator descBox = page.locator(selector).first();
                if (descBox.isVisible()) {
                    descBox.click();
                    page.waitForTimeout(500);
                    // 使用 innerText 方式填写
                    page.evaluate("([sel, text]) => { const el = document.querySelector(sel); if(el) { el.innerText = text; el.dispatchEvent(new Event('input', {bubbles: true})); } }",
                            new Object[]{selector, content});
                    log.info("标题和描述填写完成");
                    return;
                }
            } catch (Exception e) {
                log.debug("选择器 {} 不可用", selector);
            }
        }

        log.warn("未找到描述框，尝试备用方案");
        // 备用方案：直接操作第一个 contenteditable 元素
        try {
            Object filled = page.evaluate("(text) => { const el = document.querySelector('[contenteditable=true]'); if(!el) return false; el.innerText = text; el.dispatchEvent(new Event('input', {bubbles: true})); return true; }",
                    content);
            if (!Boolean.TRUE.equals(filled)) {
                throw new RuntimeException("未找到商品描述输入框");
            }
        } catch (Exception e) {
            log.error("填写描述失败", e);
            throw new RuntimeException("无法填写商品描述: " + e.getMessage(), e);
        }
    }

    /** 等待闲鱼根据主图和描述自动识别分类，不人工覆盖平台识别结果。 */
    private void waitForAutoCategory(Page page) {
        for (int attempt = 0; attempt < 5; attempt++) {
            String category = detectSelectedCategory(page);
            if (category != null && !category.isBlank()) {
                log.info("闲鱼已自动识别分类: {}", category);
                return;
            }
            page.waitForTimeout(1000);
        }
        // 发布页可能只在最终校验时完成识别；这里不阻断，交给闲鱼原生表单处理。
        log.info("暂未读取到自动分类，继续发布并由闲鱼完成智能识别");
    }

    /**
     * 检测闲鱼是否已根据图片自动选好分类。新版发布页选中后只展示分类值，
     * 不再保留旧版"选择分类"按钮。
     */
    private String detectSelectedCategory(Page page) {
        try {
            Object value = page.evaluate("""
                    () => {
                      const bodyLines = (document.body.innerText || '').split(/\\n+/)
                        .map(line => line.trim()).filter(Boolean);
                      const categoryLine = bodyLines.findIndex(line =>
                        line.replace(/\\s+/g, '').replace(/[＊*]/g, '') === '分类');
                      if (categoryLine >= 0) {
                        for (let i = categoryLine + 1; i < bodyLines.length; i++) {
                          const candidate = bodyLines[i].replace(/[▼▽]/g, '').trim();
                          if (!candidate || candidate.includes('请选择')) break;
                          if (candidate === '品牌' || candidate === '成色' ||
                              candidate === '适用部位' || candidate === '材质') break;
                          return candidate;
                        }
                      }

                      const labels = Array.from(document.querySelectorAll('*')).filter(el => {
                        const text = (el.textContent || '').replace(/\\s+/g, '');
                        return text === '分类' || text === '分类*' || text === '分类＊';
                      });
                      for (const label of labels) {
                        let container = label.parentElement;
                        for (let depth = 0; container && depth < 3; depth++, container = container.parentElement) {
                          const input = container.querySelector('input');
                          const inputValue = input && (input.value || '').trim();
                          if (inputValue && !inputValue.includes('请选择')) return inputValue;

                          const lines = (container.innerText || '').split(/\\n+/)
                            .map(line => line.trim()).filter(Boolean);
                          const labelIndex = lines.findIndex(line =>
                            line.replace(/\\s+/g, '').replace(/[＊*]/g, '') === '分类');
                          if (labelIndex >= 0) {
                            for (let i = labelIndex + 1; i < lines.length; i++) {
                              const candidate = lines[i].replace(/[▼▽]/g, '').trim();
                              if (!candidate || candidate.includes('请选择') || candidate === '品牌' ||
                                  candidate === '成色' || candidate === '适用部位' || candidate === '材质') break;
                              return candidate;
                            }
                          }
                        }
                      }
                      return null;
                    }
                    """);
            if (value instanceof String selected && !selected.isBlank()) {
                return selected;
            }
        } catch (Exception e) {
            log.debug("检测自动分类失败: {}", e.getMessage());
        }
        return null;
    }

    static String normalizeCategory(String value) {
        return value == null ? "" : value.replaceAll("\\s+", "")
                .replace("产品", "").replace("用品", "").trim();
    }

    /**
     * 填写价格
     */
    @SuppressWarnings("unchecked")
    private void fillSpecGroups(Page page, Object specGroupsObj) throws Exception {
        if (!(specGroupsObj instanceof List<?> rawGroups) || rawGroups.isEmpty()) {
            page.waitForTimeout(1000);
            return;
        }
        List<Map<String, Object>> groups = rawGroups.stream()
                .filter(Map.class::isInstance)
                .limit(2)
                .map(value -> (Map<String, Object>) value)
                .toList();
        log.info("开始填写商品规格，共{}组", groups.size());
        for (int groupIndex = 0; groupIndex < groups.size(); groupIndex++) {
            Map<String, Object> group = groups.get(groupIndex);
            String name = String.valueOf(group.getOrDefault("name", "")).trim();
            Object valuesObj = group.get("values");
            if (name.isBlank() || !(valuesObj instanceof List<?> values) || values.isEmpty()) continue;

            Locator specNameInput = page.locator("#itemProperties_" + groupIndex + "_propertyName");
            if (specNameInput.count() == 0 && groupIndex > 0) {
                page.getByText("添加规格类型", new Page.GetByTextOptions().setExact(false)).last().click();
                page.waitForTimeout(300);
                specNameInput = page.locator("#itemProperties_" + groupIndex + "_propertyName");
            }
            if (specNameInput.count() == 0) throw new RuntimeException("闲鱼规格控件未加载: 第" + (groupIndex + 1) + "组");
            specNameInput.locator("xpath=..").click();
            Locator visibleDropdown = page.locator(".ant-select-dropdown:not(.ant-select-dropdown-hidden)").last();
            visibleDropdown.getByText(name, new Locator.GetByTextOptions().setExact(true)).click();

            int valueIndex = 0;
            for (Object rawValue : values) {
                String value = String.valueOf(rawValue).trim();
                if (value.isBlank()) continue;
                if (valueIndex > 0) {
                    Locator addValue = page.getByText("添加" + name, new Page.GetByTextOptions().setExact(false));
                    if (addValue.count() == 0) addValue = page.getByText("添加规格值", new Page.GetByTextOptions().setExact(false));
                    if (addValue.count() == 0) throw new RuntimeException(name + "不支持添加多个规格值，页面控件可能已更新");
                    addValue.last().click();
                }
                Locator input = page.locator("#itemProperties_" + groupIndex + "_propertyValues_" + valueIndex + "_value");
                if (input.count() == 0) {
                    input = page.locator("input[placeholder*='具体的" + name + "']").nth(valueIndex);
                }
                input.fill(value);
                valueIndex++;
            }
            if (Boolean.TRUE.equals(group.get("imageEnabled")) && group.get("valueImages") instanceof List<?> images) {
                Locator imageSwitch = specNameInput.locator("xpath=ancestor::div[.//input[contains(@id,'propertyName')]][1]")
                        .getByText("支持添加图片", new Locator.GetByTextOptions().setExact(false));
                if (imageSwitch.count() > 0) imageSwitch.click();
                page.waitForTimeout(300);
                int imageInputOffset = 1;
                for (int i = 0; i < images.size(); i++) {
                    String imageUrl = images.get(i) == null ? "" : String.valueOf(images.get(i)).trim();
                    if (imageUrl.isBlank()) continue;
                    Path imagePath = downloadImage(imageUrl);
                    try {
                        Locator fileInputs = page.locator("input[type='file']");
                        int fileIndex = Math.min(imageInputOffset + i, fileInputs.count() - 1);
                        if (fileIndex < 1) throw new RuntimeException("规格图片上传控件未加载");
                        fileInputs.nth(fileIndex).setInputFiles(imagePath);
                        page.waitForTimeout(500);
                    } finally {
                        Files.deleteIfExists(imagePath);
                    }
                }
            }
        }
        page.waitForTimeout(800);
    }

    private void fillPrice(Page page, double price) {
        log.info("输入价格: {}", price);

        String[] priceSelectors = {
                "input[placeholder*='价格']",
                "input[placeholder*='售价']",
                "input[placeholder*='多少钱']",
                ".price input",
                "[class*='price'] input",
                "input[placeholder*='¥']",
                "input[type='number']",
                "input[class*='price']"
        };

        for (String selector : priceSelectors) {
            try {
                Locator priceInput = page.locator(selector).first();
                // 等待元素出现
                priceInput.waitFor(new Locator.WaitForOptions().setTimeout(3000));
                if (priceInput.isVisible()) {
                    priceInput.click();
                    page.waitForTimeout(300);
                    // 使用 fill 方法填写
                    priceInput.fill(String.valueOf(price));
                    log.info("价格填写完成: {}", price);
                    return;
                }
            } catch (Exception e) {
                log.debug("价格选择器 {} 不可用: {}", selector, e.getMessage());
            }
        }

        throw new RuntimeException("未找到价格输入框");
    }

    /**
     * 设置包邮
     */
    private void setFreeShipping(Page page) {
        log.info("设置包邮...");

        String[] shippingSelectors = {
                "text=包邮",
                "label:has-text('包邮')",
                "span:has-text('包邮')",
                "[class*='free-shipping']"
        };

        for (String selector : shippingSelectors) {
            try {
                Locator shippingOption = page.locator(selector).first();
                if (shippingOption.isVisible()) {
                    // 检查是否已选中
                    String className = shippingOption.getAttribute("class");
                    if (className != null && className.contains("active")) {
                        log.info("包邮已选中");
                        return;
                    }
                    shippingOption.click();
                    log.info("包邮设置完成");
                    return;
                }
            } catch (Exception e) {
                log.debug("包邮选择器 {} 不可用", selector);
            }
        }

        throw new RuntimeException("未找到包邮选项");
    }

    /**
     * 设置宝贝所在地（必须步骤）
     */
    private void setItemAddress(Page page, String address) {
        log.info("设置宝贝所在地，搜索关键词: {}", address);

        // 1. 点击"宝贝所在地"触发弹窗
        String[] triggerSelectors = {
                "[class*='addressWrap']",
                "div:has-text('宝贝所在地')",
                "span:has-text('宝贝所在地')",
                "label:has-text('宝贝所在地')",
                "[class*='location']",
                "[class*='address']"
        };

        ElementHandle modal = null;
        for (String selector : triggerSelectors) {
            try {
                List<ElementHandle> triggers = page.querySelectorAll(selector);
                for (ElementHandle trigger : triggers) {
                    if (!trigger.isVisible()) continue;
                    trigger.click();
                    page.waitForTimeout(1000);

                    // 检查弹窗是否出现
                    String[] modalSelectors = {".ant-modal-content", ".ant-modal-wrap", "[role='dialog']"};
                    for (String ms : modalSelectors) {
                        ElementHandle m = page.querySelector(ms);
                        if (m != null && m.isVisible()) {
                            modal = m;
                            log.info("已打开宝贝所在地弹窗");
                            break;
                        }
                    }
                    if (modal != null) break;
                }
                if (modal != null) break;
            } catch (Exception ignored) {
            }
        }

        if (modal == null) {
            throw new RuntimeException("未找到宝贝所在地设置入口");
        }

        // POI 接口返回的常用/附近地址已经渲染在弹窗中，优先按 POI 名称精确点击，
        // 避免再次搜索后误选同名地点或命中页面隐藏的 SEO 列表。
        try {
            List<ElementHandle> addressItems = modal.querySelectorAll("[class*='addressItem']");
            for (ElementHandle item : addressItems) {
                if (!item.isVisible()) continue;
                String text = item.innerText();
                String firstLine = text == null ? "" : text.split("\\R", 2)[0].trim();
                if (address.equals(firstLine)) {
                    item.click();
                    page.waitForTimeout(1000);
                    log.info("已从闲鱼地址列表选择 POI: {}", address);
                    return;
                }
            }
        } catch (Exception e) {
            log.debug("直接选择闲鱼 POI 失败，回退地址搜索: {}", e.getMessage());
        }

        // 2. 在弹窗中找到搜索框并输入地址
        ElementHandle searchInput = null;
        String[] inputSelectors = {
                "input[placeholder*='请输入']",
                "input[placeholder*='选择']",
                "input[placeholder*='搜索']",
                "input"
        };

        for (String selector : inputSelectors) {
            try {
                List<ElementHandle> inputs = modal.querySelectorAll(selector);
                for (ElementHandle inp : inputs) {
                    if (inp.isVisible()) {
                        searchInput = inp;
                        break;
                    }
                }
                if (searchInput != null) break;
            } catch (Exception ignored) {
            }
        }

        if (searchInput == null) {
            throw new RuntimeException("未找到宝贝所在地搜索框");
        }

        // 3. 输入地址关键词
        searchInput.click();
        searchInput.fill("");
        page.waitForTimeout(300);
        searchInput.type(address, new ElementHandle.TypeOptions().setDelay(150));
        page.waitForTimeout(2500);

        // 4. 从候选列表选择第一个选项
        try {
            // 优先查找高德地图候选
            Locator amapOptions = page.locator(".amap-sug-result .auto-item:visible, .amap-sug-result [class*='item']:visible");
            if (amapOptions.count() > 0) {
                amapOptions.first().click();
                page.waitForTimeout(1000);
                log.info("已选择高德地址候选");
            } else {
                // 回退到通用候选列表
                Locator options = page.locator(".ant-modal-content:visible [class*='addressItem']:visible, .ant-modal-content:visible [role='option']:visible");
                if (options.count() > 0) {
                    options.first().click();
                    page.waitForTimeout(1000);
                    log.info("已选择地址候选");
                } else {
                    throw new RuntimeException("未获取到可用的宝贝所在地");
                }
            }
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("地址选择失败: " + e.getMessage());
        }

        // 5. 确认弹窗关闭
        page.waitForTimeout(1000);
        log.info("宝贝所在地设置完成");
    }

    /**
     * 点击发布并等待结果（多维度检测）
     */
    private PublishResult clickPublish(Page page) {
        log.info("点击发布按钮...");

        // 再次检查分类限制
        try {
            Locator restricted = page.locator("text=网页版暂不支持发布此分类");
            if (restricted.isVisible()) {
                log.warn("检测到不支持的分类提示");
                return PublishResult.failed("该分类不支持网页版发布");
            }
        } catch (Exception ignored) {
        }

        // 找到发布按钮
        String[] publishSelectors = {
                "button:has-text('发布')",
                "button:has-text('立即发布')",
                "button[type='submit']",
                ".publish-btn button"
        };

        Locator publishBtn = null;
        boolean foundButDisabled = false;
        for (String selector : publishSelectors) {
            try {
                Locator btn = page.locator(selector).first();
                if (btn.isVisible()) {
                    if (btn.isEnabled()) {
                        publishBtn = btn;
                        log.info("找到发布按钮: {}", selector);
                        break;
                    } else {
                        foundButDisabled = true;
                        log.warn("发布按钮存在但不可用: {}", selector);
                    }
                }
            } catch (Exception ignored) {
            }
        }

        if (publishBtn == null) {
            if (foundButDisabled) {
                return PublishResult.failed("发布按钮不可用，请检查商品信息是否完整");
            }
            return PublishResult.failed("未找到发布按钮");
        }

        // 点击发布
        publishBtn.click();
        log.info("已点击发布按钮");

        // 等待发布处理（参考xianyu-auto-reply）
        log.info("等待5秒，让发布请求处理...");
        page.waitForTimeout(5000);
        
        log.info("检查页面是否跳转...");
        page.waitForTimeout(3000);

        // 截图保存
        String screenshotAfter = captureScreenshot(page);

        // 多维度检测发布结果
        String currentUrl = page.url();
        log.info("当前页面URL: {}", currentUrl);
        
        String pageText = "";
        try {
            pageText = (String) page.evaluate("() => document.body.innerText");
        } catch (Exception ignored) {
        }

        // 1. 检查 URL 是否跳转到商品详情页
        if (Pattern.compile("https?://(?:www\\.)?goofish\\.com/item(?:/|\\?|$)")
                .matcher(currentUrl).find()) {
            String itemId = extractItemId(currentUrl);
            log.info("商品发布成功！链接: {}", currentUrl);
            return PublishResult.success(currentUrl, itemId);
        }

        // 2. 检查页面是否有成功提示
        if (!currentUrl.contains("publish") &&
                (pageText.contains("发布成功") || pageText.contains("已发布"))) {
            log.info("商品发布成功（页面显示成功提示）");
            return PublishResult.success(currentUrl, null);
        }

        // 3. 检查是否有下架/删除按钮（确认在商品详情页）
        if (pageText.contains("下架") && pageText.contains("删除")) {
            log.info("商品发布成功（检测到管理按钮）");
            return PublishResult.success(currentUrl, null);
        }

        // 4. 检查是否有错误提示
        if (pageText.contains("发布失败") || pageText.contains("错误")) {
            log.error("商品发布失败，页面显示错误提示");
            return PublishResult.failed("页面显示发布失败");
        }

        // 5. 检查是否仍在发布页
        if (currentUrl.contains("publish") || currentUrl.contains("发闲置")) {
            log.warn("页面未跳转，可能发布失败。URL: {}", currentUrl);
            log.warn("页面文本前200字符: {}", pageText.substring(0, Math.min(200, pageText.length())));
            return PublishResult.failed("页面未跳转，可能发布失败（宝贝所在地未设置/内容触发审核/账号风控）", screenshotAfter);
        }

        log.warn("无法确认发布状态。URL: {}", currentUrl);
        log.warn("页面文本前200字符: {}", pageText.substring(0, Math.min(200, pageText.length())));
        return PublishResult.failed("无法确认发布状态", screenshotAfter);
    }

    /**
     * 从 URL 提取商品 ID
     */
    private String extractItemId(String url) {
        // 格式: https://www.goofish.com/item/123456 或 ?id=123456
        Pattern pattern = Pattern.compile("id=(\\d+)");
        Matcher matcher = pattern.matcher(url);
        if (matcher.find()) {
            return matcher.group(1);
        }
        // 尝试从路径提取
        String[] parts = url.split("/item/");
        if (parts.length > 1) {
            return parts[1].split("[?#]")[0];
        }
        return null;
    }

    /**
     * 截图保存（base64 编码）
     */
    private String captureScreenshot(Page page) {
        try {
            Page.ScreenshotOptions options = new Page.ScreenshotOptions();
            options.setType(ScreenshotType.PNG);
            byte[] screenshotBytes = page.screenshot(options);
            return java.util.Base64.getEncoder().encodeToString(screenshotBytes);
        } catch (Exception e) {
            log.warn("截图失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 将失败现场保存到日志目录，同时返回 Base64 供发布记录继续使用。
     */
    private String captureFailureScreenshot(Page page, Long accountId) {
        try {
            Path screenshotDir = Path.of("logs", LocalDate.now().format(SCREENSHOT_DATE_FORMAT));
            Files.createDirectories(screenshotDir);
            String filenameStem = "playwright-failure-account-" +
                    (accountId != null ? accountId : "unknown") + "-" +
                    LocalDateTime.now().format(SCREENSHOT_TIME_FORMAT);
            Path screenshotPath = screenshotDir.resolve(filenameStem + ".png")
                    .toAbsolutePath().normalize();
            Path htmlPath = screenshotDir.resolve(filenameStem + ".html")
                    .toAbsolutePath().normalize();

            Page.ScreenshotOptions options = new Page.ScreenshotOptions()
                    .setType(ScreenshotType.PNG)
                    .setFullPage(true)
                    .setPath(screenshotPath);
            byte[] screenshotBytes = page.screenshot(options);
            log.error("Playwright失败截图已保存: {}", screenshotPath);

            try {
                Files.writeString(htmlPath, page.content(), StandardCharsets.UTF_8);
                log.error("Playwright失败页面HTML已保存: {}", htmlPath);
            } catch (Exception htmlError) {
                log.warn("保存Playwright失败页面HTML失败: {}", htmlError.getMessage());
            }
            return java.util.Base64.getEncoder().encodeToString(screenshotBytes);
        } catch (Exception e) {
            log.warn("保存Playwright失败截图失败: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 清理临时文件
     */
    private void cleanupTempFiles(List<Path> tempPaths) {
        for (Path path : tempPaths) {
            try {
                if (Files.exists(path)) {
                    Files.delete(path);
                    log.debug("清理临时文件: {}", path);
                }
            } catch (Exception e) {
                log.warn("清理临时文件失败: {}", path, e);
            }
        }
    }

    // ==================== publishItemFull: 支持完整字段 ====================

    /**
     * 发布商品到闲鱼（完整版，支持所有字段）
     *
     * @param itemData 商品数据：
     *                 images(List<String>), title, description, price(Double),
     *                 originalPrice(Double), condition(String), brand(String),
     *                 shippingType(Integer: 1=包邮,2=自付), address(String)
     * @param cookieStr Cookie字符串
     * @param accountId 账号ID
     * @return 发布结果
     */
    public PublishResult publishItemFull(Map<String, Object> itemData, String cookieStr, Long accountId) {
        return publishWithApiFirst(itemData, cookieStr, accountId, true);
    }

    private PublishResult publishWithApiFirst(Map<String, Object> itemData, String cookieStr,
                                              Long accountId, boolean full) {
        if ("browser".equalsIgnoreCase(publishMode)) {
            return runBrowser(itemData, cookieStr, accountId, full);
        }
        // 自付运费的最终API字段仍未通过抓包确认，api-first模式下保留浏览器实现。
        Object shipping = itemData == null ? null : itemData.get("shippingType");
        if (shipping instanceof Number number && number.intValue() == 2) {
            if ("api-only".equalsIgnoreCase(publishMode)) {
                return PublishResult.failedWithCode("UNSUPPORTED_SHIPPING_MODE", "接口发布暂不支持自付运费");
            }
            return runBrowser(itemData, cookieStr, accountId, full);
        }

        XianyuApiPublisher.Attempt attempt = xianyuApiPublisher.publish(itemData, cookieStr, accountId);
        if (attempt.getStatus() == XianyuApiPublisher.Attempt.Status.SUCCESS) {
            return PublishResult.success(attempt.getItemUrl(), attempt.getItemId());
        }
        if (attempt.getStatus() == XianyuApiPublisher.Attempt.Status.FALLBACK
                && !"api-only".equalsIgnoreCase(publishMode)) {
            log.warn("API发布触发验证，切换Playwright: accountId={}, stage={}", accountId, attempt.getStage());
            String latestCookie = attempt.getLatestCookie() == null || attempt.getLatestCookie().isBlank()
                    ? cookieStr : attempt.getLatestCookie();
            return runBrowser(itemData, latestCookie, accountId, full);
        }
        if (attempt.getStatus() == XianyuApiPublisher.Attempt.Status.FAILED
                && "ADDRESS_NOT_RESOLVED".equals(attempt.getErrorCode())
                && !"api-only".equalsIgnoreCase(publishMode)) {
            String latestCookie = attempt.getLatestCookie() == null || attempt.getLatestCookie().isBlank()
                    ? cookieStr : attempt.getLatestCookie();
            return runBrowser(itemData, latestCookie, accountId, full);
        }
        return PublishResult.failedWithCode(attempt.getErrorCode(), attempt.getMessage());
    }

    private PublishResult runBrowser(Map<String, Object> itemData, String cookieStr,
                                     Long accountId, boolean full) {
        return runSerialized(() -> full
                ? publishItemFullWithCallback(itemData, cookieStr, accountId, null)
                : publishItemWithCallback(itemData, cookieStr, accountId, null));
    }

    /**
     * 发布商品到闲鱼（完整版，异步版本）
     */
    public void publishItemFullAsync(Map<String, Object> itemData, String cookieStr, Long accountId, ProgressCallback callback) {
        try {
            PublishResult result = publishItemFull(itemData, cookieStr, accountId);
            if (callback != null) {
                if (result.isSuccess()) {
                    callback.onComplete(result.getItemUrl());
                } else {
                    callback.onFailed(result.getMessage());
                }
            }
        } catch (Exception e) {
            if (callback != null) callback.onFailed(e.getMessage());
        }
    }

    private PublishResult publishItemFullWithCallback(Map<String, Object> itemData, String cookieStr, Long accountId, ProgressCallback callback) {
        BrowserContext context = null;
        Page page = null;
        List<Path> tempImagePaths = new ArrayList<>();
        String screenshot = null;
        PublishLog publishLog = null;

        try {
            String title = (String) itemData.get("title");
            log.info("[发布开始-完整版] accountId={}, title={}", accountId, title);

            publishLog = publishLogService.createLog(accountId, title, "publishing");
            validateItemData(itemData, cookieStr, true);

            context = initBrowserContext();
            page = context.newPage();
            addAntiDetectionScripts(page);

            injectCookies(context, cookieStr);
            navigateToPublish(page);
            checkLoginStatus(page);
            waitForReactRender(page);
            detectCaptcha(page);

            // 下载图片
            log.info("开始下载图片...");
            @SuppressWarnings("unchecked")
            List<String> imageUrls = (List<String>) itemData.get("images");
            if (imageUrls == null || imageUrls.isEmpty()) {
                throw new RuntimeException("商品图片列表为空");
            }
            List<String> failedImages = new ArrayList<>();
            for (String url : imageUrls) {
                try {
                    Path tempPath = downloadImage(url);
                    tempImagePaths.add(tempPath);
                } catch (Exception e) {
                    log.warn("下载图片失败: {}", url, e);
                    failedImages.add(url);
                }
            }
            if (tempImagePaths.isEmpty()) {
                throw new RuntimeException("没有成功下载任何图片，请检查图片URL: " +
                        String.join(", ", failedImages));
            }
            if (!failedImages.isEmpty()) {
                log.warn("部分图片下载失败: {}", failedImages);
            }

            // 上传图片
            uploadImages(page, tempImagePaths);

            // 等待图片上传 + 分类自动识别
            log.info("等待图片上传和分类自动识别...");
            page.waitForTimeout(5000);

            // 填写标题+描述
            String description = (String) itemData.get("description");
            fillDescription(page, title, description);

            // 等待闲鱼根据主图和描述自动识别分类
            page.waitForTimeout(3000);
            waitForAutoCategory(page);

            // 填写商品规格（可选，最多两组）
            fillSpecGroups(page, itemData.get("specGroups"));

            // 输入价格
            Object priceObj = itemData.get("price");
            double price = parseDouble(priceObj);
            fillPrice(page, price);

            // 输入原价（可选）
            Object originalPriceObj = itemData.get("originalPrice");
            double originalPrice = parseDouble(originalPriceObj);
            if (originalPrice > 0) {
                fillOriginalPrice(page, originalPrice);
            }

            // 设置品牌（可选）
            String brand = (String) itemData.get("brand");
            if (brand != null && !brand.isBlank()) {
                fillBrand(page, brand);
            }

            // 跳过服务选择
            page.waitForTimeout(3000);

            // 设置运费
            Object shippingTypeObj = itemData.get("shippingType");
            int shippingType = 1; // 默认包邮
            if (shippingTypeObj instanceof Number) {
                shippingType = ((Number) shippingTypeObj).intValue();
            }
            if (shippingType == 2) {
                setSelfPaidShipping(page);
            } else {
                setFreeShipping(page);
            }

            // 设置宝贝所在地
            String address = (String) itemData.get("address");
            if (address == null || address.isBlank()) {
                address = publishAddressService.resolveAddress(accountId);
            }
            if (address == null || address.isBlank()) {
                throw new RuntimeException("未获取到可用的宝贝所在地");
            }
            setItemAddress(page, address);

            if (publishLog != null) {
                publishLogService.updateLogAddress(publishLog.getId(), address);
            }

            // 点击发布
            PublishResult result = clickPublish(page);

            screenshot = result.isSuccess()
                    ? captureScreenshot(page)
                    : captureFailureScreenshot(page, accountId);
            result.setScreenshot(screenshot);

            if (publishLog != null) {
                if (result.isSuccess()) {
                    publishLogService.updateLog(publishLog.getId(), "success", result.getItemUrl(), result.getItemId(), null, null);
                } else {
                    publishLogService.updateLog(publishLog.getId(), "failed", null, null, result.getMessage(), screenshot);
                }
            }

            log.info("[发布结束-完整版] success={}, message={}", result.isSuccess(), result.getMessage());
            return result;

        } catch (Exception e) {
            log.error("Playwright发布失败（完整版）", e);
            if (page != null) {
                screenshot = captureFailureScreenshot(page, accountId);
            }
            if (publishLog != null) {
                publishLogService.updateLog(publishLog.getId(), "failed", null, null, e.getMessage(), screenshot);
            }
            PublishResult failed = PublishResult.failedWithCode(classifyError(e), "发布失败: " + e.getMessage());
            failed.setScreenshot(screenshot);
            return failed;
        } finally {
            cleanupTempFiles(tempImagePaths);
            if (context != null) {
                try {
                    context.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    /**
     * 填写原价（划线价）
     */
    private void fillOriginalPrice(Page page, double originalPrice) {
        log.info("输入原价: {}", originalPrice);

        String[] originalPriceSelectors = {
                "input[placeholder*='原价']",
                "input[placeholder*='划线价']",
                ".original-price input",
                "[class*='original-price'] input",
                "[class*='originalPrice'] input"
        };

        for (String selector : originalPriceSelectors) {
            try {
                Locator priceInput = page.locator(selector).first();
                priceInput.waitFor(new Locator.WaitForOptions().setTimeout(3000));
                if (priceInput.isVisible()) {
                    priceInput.click();
                    page.waitForTimeout(300);
                    priceInput.fill(String.valueOf(originalPrice));
                    log.info("原价填写完成: {}", originalPrice);
                    return;
                }
            } catch (Exception e) {
                log.debug("原价选择器 {} 不可用: {}", selector, e.getMessage());
            }
        }
        log.warn("未找到原价输入框，跳过");
    }

    /**
     * 填写品牌
     */
    private void fillBrand(Page page, String brand) {
        log.info("填写品牌: {}", brand);

        String[] brandSelectors = {
                "input[placeholder*='品牌']",
                "[class*='brand'] input",
                "div:has-text('品牌') + div input",
                "label:has-text('品牌') + input"
        };

        for (String selector : brandSelectors) {
            try {
                Locator brandInput = page.locator(selector).first();
                brandInput.waitFor(new Locator.WaitForOptions().setTimeout(3000));
                if (brandInput.isVisible()) {
                    brandInput.click();
                    page.waitForTimeout(300);
                    brandInput.fill(brand);
                    log.info("品牌填写完成: {}", brand);
                    return;
                }
            } catch (Exception e) {
                log.debug("品牌选择器 {} 不可用: {}", selector, e.getMessage());
            }
        }
        throw new RuntimeException("未找到品牌输入框: " + brand);
    }

    /**
     * 设置自付运费
     */
    private void setSelfPaidShipping(Page page) {
        log.info("设置自付运费...");

        String[] shippingSelectors = {
                "text=自付",
                "label:has-text('自付')",
                "span:has-text('自付')",
                "[class*='self-paid']"
        };

        for (String selector : shippingSelectors) {
            try {
                Locator shippingOption = page.locator(selector).first();
                if (shippingOption.isVisible()) {
                    shippingOption.click();
                    log.info("自付运费设置完成");
                    return;
                }
            } catch (Exception e) {
                log.debug("自付运费选择器 {} 不可用", selector);
            }
        }
        throw new RuntimeException("未找到自付运费选项");
    }

    /**
     * 解析double值
     */
    private double parseDouble(Object obj) {
        if (obj == null) return 0;
        if (obj instanceof Number) return ((Number) obj).doubleValue();
        if (obj instanceof String) {
            try {
                return Double.parseDouble((String) obj);
            } catch (NumberFormatException e) {
                log.warn("无法解析数值: {}", obj);
                return 0;
            }
        }
        return 0;
    }

    @SuppressWarnings("unchecked")
    private void validateItemData(Map<String, Object> itemData, String cookieStr, boolean full) {
        if (itemData == null) throw new IllegalArgumentException("商品数据不能为空");
        String title = (String) itemData.get("title");
        if (title == null || title.isBlank()) throw new IllegalArgumentException("商品标题不能为空");
        if (title.length() > 30) throw new IllegalArgumentException("商品标题不能超过30字");
        if (parseDouble(itemData.get("price")) <= 0) throw new IllegalArgumentException("商品价格必须大于0");
        List<String> images = (List<String>) itemData.get("images");
        if (images == null || images.isEmpty()) throw new IllegalArgumentException("商品图片列表为空");
        if (images.size() > 1) throw new IllegalArgumentException("当前发布仅支持1张商品图片");
        for (String image : images) {
            if (image == null || image.isBlank()) throw new IllegalArgumentException("图片地址不能为空");
            URI uri = URI.create(image);
            String scheme = uri.getScheme();
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)
                    && !"file".equalsIgnoreCase(scheme)) {
                throw new IllegalArgumentException("图片地址仅支持HTTP(S)或本地文件");
            }
        }
        if (cookieStr == null || cookieStr.isBlank()) throw new IllegalArgumentException("Cookie不能为空");
    }

    private String classifyError(Exception e) {
        if (e instanceof CaptchaRequiredException) return "CAPTCHA_REQUIRED";
        if (e instanceof IllegalArgumentException) return "VALIDATION_ERROR";
        String message = e.getMessage() == null ? "" : e.getMessage();
        if (message.contains("Cookie") || message.contains("登录")) return "COOKIE_EXPIRED";
        if (message.contains("分类")) return "CATEGORY_NOT_FOUND";
        if (message.contains("图片") || message.contains("上传")) return "IMAGE_FAILED";
        if (message.contains("浏览器") || message.contains("Playwright")) return "BROWSER_UNAVAILABLE";
        return "PUBLISH_FAILED";
    }
}
