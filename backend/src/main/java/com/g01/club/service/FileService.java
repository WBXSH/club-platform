package com.g01.club.service;

import com.g01.club.vo.FileVO;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

/**
 * 票据文件存储：上传、元数据、读取。
 *
 * <p>文件与元数据都存 MinIO（bucket 由 {@code g01.storage.minio.bucket} 配置），
 * 每个文件配一个 {@code .json} 元数据对象，保存原始文件名、Content-Type、大小、上传人。
 * 不新增数据库表，兼容原 {@code settlement.attachment_urls} 字段。
 */
public interface FileService {

    /** 上传并返回可写入 attachment_urls 的访问地址 */
    FileVO upload(MultipartFile file);

    /** 读取元数据（含权限校验） */
    FileVO meta(String id);

    /** 读取文件内容（含权限校验） */
    StoredFile load(String id);

    /**
     * 删除票据（上传人本人或管理员）。
     *
     * @return true=已删除；false=已被结项单引用，未删除（仅从表单移除）
     */
    boolean delete(String id);

    /**
     * @param meta     文件元数据
     * @param resource 对象存储流（由 MVC 写出后关闭）
     */
    record StoredFile(FileVO meta, Resource resource) {
    }
}
