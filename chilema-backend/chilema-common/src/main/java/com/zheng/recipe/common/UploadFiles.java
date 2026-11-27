package com.zheng.recipe.common;

import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * @className UploadFiles
 * @description 删除用户上传的图片文件，小程序后端的违规回调和管理后台的人工删除共用
 * @author zhengchaoqun
 * @date 2026/11/27 16:17
 */
@Slf4j
public final class UploadFiles {

    /** 缩略图存放的子目录，结构与原图一致：.thumbs/日期/文件名.jpg */
    public static final String THUMB_DIR = ".thumbs";

    private UploadFiles() {
    }

    /**
     * 一张图片的缩略图在上传目录下的相对路径
     */
    public static String thumbRelativePath(String relativePath) {
        return THUMB_DIR + "/" + relativePath + ".jpg";
    }

    /**
     * 删除上传目录下的一张图片。删除后引用它的菜谱、头像会显示为占位图
     *
     * @param uploadDir    上传根目录
     * @param relativePath 图片相对上传根目录的路径
     */
    public static void delete(String uploadDir, String relativePath) {
        Path root = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path target = root.resolve(relativePath).normalize();
        // 路径来自数据库，仍然校验必须落在上传目录内，防止误删其他文件
        if (!target.startsWith(root)) {
            log.error("拒绝删除上传目录之外的文件, relativePath={}", relativePath);
            return;
        }
        try {
            Files.deleteIfExists(target);
            // 缩略图一并删掉，否则违规图片在列表里还能看到
            Files.deleteIfExists(root.resolve(thumbRelativePath(relativePath)).normalize());
        } catch (IOException e) {
            log.error("删除图片失败, target={}", target, e);
        }
    }
}
