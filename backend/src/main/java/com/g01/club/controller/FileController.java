package com.g01.club.controller;

import com.g01.club.common.Result;
import com.g01.club.security.RequireRole;
import com.g01.club.service.FileService;
import com.g01.club.vo.FileVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * 票据文件接口。
 *
 * <p>所有接口都需要登录：上传仅本人可用；读取允许「上传人本人 / 审核员 / 管理员」。
 * 前端不直接把 URL 放进 img src（无法携带 Token），而是用 Axios 以 Blob 读取后再预览/下载。
 */
@Tag(name = "00-票据文件")
@RestController
@RequestMapping("/api/files")
@RequireRole({"STUDENT", "REVIEWER", "ADMIN"})
public class FileController {

    private final FileService fileService;

    public FileController(FileService fileService) {
        this.fileService = fileService;
    }

    @Operation(summary = "上传票据", description = "multipart/form-data，字段名 file；支持 JPG/PNG/GIF/WebP/PDF，单文件 ≤20MB")
    @PostMapping("/upload")
    public Result<FileVO> upload(@RequestParam("file") MultipartFile file) {
        return Result.ok(fileService.upload(file), "上传成功");
    }

    @Operation(summary = "票据元数据", description = "展示原始文件名、大小、类型，不返回文件内容")
    @GetMapping("/{id}/meta")
    public Result<FileVO> meta(@PathVariable String id) {
        return Result.ok(fileService.meta(id));
    }

    @Operation(summary = "删除票据", description = "上传人本人或管理员可删；已被结项单引用时返回 false，仅从表单移除不删对象")
    @DeleteMapping("/{id}")
    public Result<Boolean> delete(@PathVariable String id) {
        boolean deleted = fileService.delete(id);
        return Result.ok(deleted, deleted ? "票据已删除" : "票据已被结项单引用，仅从表单移除");
    }

    @Operation(summary = "预览票据", description = "图片/PDF 以 inline 返回，前端用 Blob 渲染")
    @GetMapping("/{id}")
    public ResponseEntity<Resource> preview(@PathVariable String id) {
        return render(id, false);
    }

    @Operation(summary = "下载票据", description = "以 attachment 返回，文件名使用上传时的原始名称")
    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable String id) {
        return render(id, true);
    }

    private ResponseEntity<Resource> render(String id, boolean download) {
        FileService.StoredFile file = fileService.load(id);
        FileVO meta = file.meta();
        ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(meta.getName(), StandardCharsets.UTF_8)
                .build();
        CacheControl cache = download
                ? CacheControl.noStore()
                : CacheControl.maxAge(Duration.ofMinutes(30)).cachePrivate();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(meta.getContentType()))
                .contentLength(meta.getSize())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                // 禁止浏览器猜类型：即使内容被伪装，也不会当 HTML 执行
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(cache)
                .body(file.resource());
    }
}
