package com.feijimiao.xianyuassistant.service;

import org.springframework.web.multipart.MultipartFile;

/**
 * 发布商品本地图片服务
 * 将图片保存到本地磁盘（非上传到闲鱼CDN）
 */
public interface PublishImageService {

    /**
     * 上传图片文件到本地磁盘
     *
     * @param file 图片文件
     * @return 相对路径（如 uploads/publish/2026/06/28/xxx.jpg）
     */
    String uploadImage(MultipartFile file);

    /**
     * 从URL下载图片保存到本地磁盘
     *
     * @param imageUrl 图片URL
     * @return 相对路径（如 uploads/publish/2026/06/28/xxx.jpg）
     */
    String uploadImageFromUrl(String imageUrl);
}
