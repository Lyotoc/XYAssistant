package com.feijimiao.xianyuassistant.service.impl;

import com.feijimiao.xianyuassistant.service.PublishImageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import java.util.UUID;

/**
 * 发布商品本地图片服务实现
 * 将图片保存到本地磁盘 uploads/publish/{yyyy}/{MM}/{dd}/ 目录
 */
@Slf4j
@Service
public class PublishImageServiceImpl implements PublishImageService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp");
    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024; // 10MB
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    @Value("${publish.image.upload-dir:uploads/publish}")
    private String uploadBaseDir;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(30))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Override
    public String uploadImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("文件不能为空");
        }

        // 验证文件类型
        String originalFilename = file.getOriginalFilename();
        String extension = getExtension(originalFilename);
        if (!ALLOWED_EXTENSIONS.contains(extension.toLowerCase())) {
            throw new IllegalArgumentException("不支持的文件类型，仅支持: " + String.join(", ", ALLOWED_EXTENSIONS));
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.toLowerCase().startsWith("image/")) {
            throw new IllegalArgumentException("上传内容不是有效图片");
        }

        // 验证文件大小
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("文件大小不能超过10MB");
        }

        try {
            // 生成保存路径
            String relativePath = generateRelativePath(extension);
            Path absolutePath = Paths.get(relativePath).toAbsolutePath();

            // 确保目录存在
            Files.createDirectories(absolutePath.getParent());

            // 保存文件
            file.transferTo(absolutePath.toFile());

            log.info("图片上传成功: originalFilename={}, savedPath={}", originalFilename, relativePath);
            return "/" + relativePath;

        } catch (IOException e) {
            log.error("保存图片失败: {}", originalFilename, e);
            throw new RuntimeException("保存图片失败: " + e.getMessage());
        }
    }

    @Override
    public String uploadImageFromUrl(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            throw new IllegalArgumentException("图片URL不能为空");
        }

        try {
            // 下载图片
            byte[] imageData = downloadImage(imageUrl);
            if (imageData == null || imageData.length == 0) {
                throw new RuntimeException("下载图片失败或图片为空");
            }

            // 验证文件大小
            if (imageData.length > MAX_FILE_SIZE) {
                throw new IllegalArgumentException("图片大小不能超过10MB");
            }

            // 从URL推断扩展名
            String extension = getExtensionFromUrl(imageUrl);
            if (!ALLOWED_EXTENSIONS.contains(extension.toLowerCase())) {
                extension = "jpg"; // 默认使用jpg
            }

            // 生成保存路径
            String relativePath = generateRelativePath(extension);
            Path absolutePath = Paths.get(relativePath).toAbsolutePath();

            // 确保目录存在
            Files.createDirectories(absolutePath.getParent());

            // 保存文件
            Files.write(absolutePath, imageData);

            log.info("从URL下载图片成功: url={}, savedPath={}", imageUrl, relativePath);
            return "/" + relativePath;

        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.error("从URL下载图片失败: {}", imageUrl, e);
            throw new RuntimeException("从URL下载图片失败: " + e.getMessage());
        }
    }

    /**
     * 生成相对路径: uploads/publish/{yyyy}/{MM}/{dd}/{uuid}.{ext}
     */
    private String generateRelativePath(String extension) {
        String datePath = LocalDate.now().format(DATE_FORMATTER);
        String uuid = UUID.randomUUID().toString().replace("-", "");
        String cleanExt = extension.startsWith(".") ? extension.substring(1) : extension;
        return uploadBaseDir + "/" + datePath + "/" + uuid + "." + cleanExt;
    }

    /**
     * 从文件名获取扩展名
     */
    private String getExtension(String filename) {
        if (filename == null || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf(".") + 1);
    }

    /**
     * 从URL推断图片扩展名
     */
    private String getExtensionFromUrl(String url) {
        String path = url;
        // 去除查询参数
        int queryIndex = path.indexOf('?');
        if (queryIndex > 0) {
            path = path.substring(0, queryIndex);
        }
        // 去除fragment
        int fragmentIndex = path.indexOf('#');
        if (fragmentIndex > 0) {
            path = path.substring(0, fragmentIndex);
        }

        String ext = getExtension(path);
        if (ext.isEmpty()) {
            return "jpg";
        }
        return ext;
    }

    /**
     * 从URL下载图片字节数据
     */
    private byte[] downloadImage(String imageUrl) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(imageUrl))
                .timeout(Duration.ofSeconds(30))
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .GET()
                .build();

        HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());

        if (response.statusCode() == 200) {
            String contentType = response.headers().firstValue("Content-Type").orElse("");
            if (!contentType.isBlank() && !contentType.toLowerCase().startsWith("image/")) {
                throw new IOException("远程地址返回的不是图片: " + contentType);
            }
            long contentLength = response.headers().firstValueAsLong("Content-Length").orElse(-1);
            if (contentLength > MAX_FILE_SIZE) {
                throw new IOException("图片大小不能超过10MB");
            }
            try (InputStream input = response.body()) {
                byte[] bytes = input.readNBytes((int) MAX_FILE_SIZE + 1);
                if (bytes.length > MAX_FILE_SIZE) {
                    throw new IOException("图片大小不能超过10MB");
                }
                return bytes;
            }
        } else {
            response.body().close();
            log.error("下载图片失败: HTTP {}", response.statusCode());
            return null;
        }
    }
}
