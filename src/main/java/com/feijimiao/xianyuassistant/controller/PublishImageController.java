package com.feijimiao.xianyuassistant.controller;

import com.feijimiao.xianyuassistant.common.ResultObject;
import com.feijimiao.xianyuassistant.service.PublishImageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * 发布商品本地图片上传控制器
 * 将图片保存到本地磁盘（非上传到闲鱼CDN）
 */
@Slf4j
@RestController
@RequestMapping("/api/publish")
@CrossOrigin(origins = "*")
public class PublishImageController {

    @Autowired
    private PublishImageService publishImageService;

    /**
     * 上传图片文件到本地磁盘
     *
     * @param file 图片文件
     * @return 相对路径
     */
    @PostMapping("/image/upload")
    public ResultObject<String> uploadImage(@RequestParam("file") MultipartFile file) {
        try {
            log.info("上传图片: filename={}, size={}", file.getOriginalFilename(), file.getSize());

            String relativePath = publishImageService.uploadImage(file);
            return ResultObject.success(relativePath, "图片上传成功");

        } catch (IllegalArgumentException e) {
            log.warn("图片上传参数错误: {}", e.getMessage());
            return ResultObject.validateFailed(e.getMessage());
        } catch (Exception e) {
            log.error("图片上传失败", e);
            return ResultObject.failed("图片上传失败: " + e.getMessage());
        }
    }

    /**
     * 从URL下载图片保存到本地磁盘
     *
     * @param imageUrl 图片URL
     * @return 相对路径
     */
    @PostMapping("/image/uploadFromUrl")
    public ResultObject<String> uploadImageFromUrl(@RequestParam("imageUrl") String imageUrl) {
        try {
            log.info("从URL上传图片: url={}", imageUrl);

            String relativePath = publishImageService.uploadImageFromUrl(imageUrl);
            return ResultObject.success(relativePath, "图片下载保存成功");

        } catch (IllegalArgumentException e) {
            log.warn("图片URL参数错误: {}", e.getMessage());
            return ResultObject.validateFailed(e.getMessage());
        } catch (Exception e) {
            log.error("从URL上传图片失败", e);
            return ResultObject.failed("从URL上传图片失败: " + e.getMessage());
        }
    }
}
