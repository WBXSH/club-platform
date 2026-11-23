package com.g01.club.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 上传文件的对外视图。
 *
 * <p>{@code url}/{@code previewUrl} 都是站内绝对路径（以 /api 开头），
 * 前端统一通过带 Token 的 Axios 以 Blob 方式读取，避免把 JWT 放进图片 URL。
 */
@Data
public class FileVO {

    private String id;
    private String name;
    private String url;
    private String previewUrl;
    private String downloadUrl;
    private String contentType;
    private long size;
    /** 是否图片（前端据此决定用缩略图还是文件图标） */
    private boolean image;
    private LocalDateTime uploadedAt;
}
