package com.g01.club.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.g01.club.common.BusinessException;
import com.g01.club.common.ResultCode;
import com.g01.club.mapper.SettlementMapper;
import com.g01.club.security.LoginUser;
import com.g01.club.security.UserContext;
import com.g01.club.service.FileService;
import com.g01.club.service.storage.ObjectStorage;
import com.g01.club.service.storage.StorageException;
import com.g01.club.service.storage.StorageNotFoundException;
import com.g01.club.vo.FileVO;
import jakarta.annotation.PostConstruct;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 票据对象存储实现（MinIO）。
 *
 * <p>对象键结构（bucket 内）：
 * <pre>
 *   receipts/{32位id}.png     实际文件
 *   receipts/{32位id}.json    元数据：原始文件名、类型、大小、上传人
 * </pre>
 *
 * <p>为什么用 id + 元数据对象而不是原始文件名：
 * <ul>
 *   <li>避免中文/特殊字符、路径穿越与重名覆盖；</li>
 *   <li>原始文件名只用于展示与 Download 头，不参与对象键；</li>
 *   <li>不新增数据库表，attachment_urls 继续存 {@code /api/files/{id}}。</li>
 * </ul>
 *
 * <p>文件与元数据都在 MinIO，不再写本地目录；多副本后端可共享同一 bucket。
 *
 * <p>安全：只接受 JPG/PNG/GIF/WebP/PDF，校验扩展名 + 文件头；读取时校验 UUID 格式，
 * 并按「上传人本人 / 审核员 / 管理员」做权限判断。
 */
@Service
@Slf4j
public class FileServiceImpl implements FileService {

    private static final Pattern ID_PATTERN = Pattern.compile("[a-f0-9]{32}");

    /** 对象键前缀：bucket 里可能还有别的业务对象，票据统一放这个“目录”下 */
    private static final String KEY_PREFIX = "receipts/";

    /** 扩展名 → 对外 Content-Type（也是允许上传的白名单） */
    private static final Map<String, String> EXT_TYPES = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "gif", "image/gif",
            "webp", "image/webp",
            "pdf", "application/pdf");

    private final ObjectMapper objectMapper;
    private final ObjectStorage storage;
    private final SettlementMapper settlementMapper;
    private final long maxSizeBytes;

    public FileServiceImpl(
            ObjectMapper objectMapper,
            ObjectStorage storage,
            SettlementMapper settlementMapper,
            @Value("${g01.upload.max-size-bytes:20971520}") long maxSizeBytes
    ) {
        this.objectMapper = objectMapper;
        this.storage = storage;
        this.settlementMapper = settlementMapper;
        this.maxSizeBytes = maxSizeBytes;
    }

    @PostConstruct
    public void init() {
        log.info("票据存储初始化完成 storage={} maxSize={}MB",
                storage.description(), maxSizeBytes / 1024 / 1024);
    }

    @Override
    public FileVO upload(MultipartFile file) {
        LoginUser user = UserContext.require();
        if (file == null || file.isEmpty()) {
            throw BusinessException.paramError("请选择要上传的票据文件");
        }
        if (file.getSize() > maxSizeBytes) {
            throw BusinessException.paramError("单个票据不能超过 " + (maxSizeBytes / 1024 / 1024) + "MB");
        }

        String originalName = cleanOriginalName(file.getOriginalFilename());
        String ext = extensionOf(originalName);
        if (!EXT_TYPES.containsKey(ext)) {
            throw BusinessException.paramError("仅支持 JPG、PNG、GIF、WebP、PDF 格式");
        }

        String id = UUID.randomUUID().toString().replace("-", "");
        String storedName = KEY_PREFIX + id + "." + canonicalExt(ext);
        String contentType = EXT_TYPES.get(ext);

        Meta meta = new Meta();
        meta.setId(id);
        meta.setStoredName(storedName);
        meta.setOriginalName(originalName);
        meta.setContentType(contentType);
        meta.setSize(file.getSize());
        meta.setUploaderId(user.getId());
        meta.setUploaderName(user.getRealName());
        meta.setUploadedAt(LocalDateTime.now().toString());

        // 只打开一次流：先读 12 字节做魔数校验，再把「已读字节 + 剩余流」拼回去交给 MinIO。
        // 不能校验完关闭后再 file.getInputStream()，那依赖容器是否缓存 multipart 内容。
        try (InputStream in = openVerifiedStream(file, ext)) {
            storage.put(storedName, in, file.getSize(), contentType);
        } catch (IOException ex) {
            log.error("读取上传文件失败 id={}", id, ex);
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "票据保存失败，请稍后重试");
        } catch (StorageException ex) {
            log.error("写入对象存储失败 id={}", id, ex);
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "票据保存失败，请稍后重试");
        }

        try {
            byte[] metaBytes = objectMapper.writeValueAsBytes(meta);
            try (InputStream metaIn = new ByteArrayInputStream(metaBytes)) {
                storage.put(metaKey(id), metaIn, metaBytes.length, "application/json");
            }
        } catch (JsonProcessingException ex) {
            removeQuietly(storedName);
            log.error("序列化票据元数据失败 id={}", id, ex);
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "票据保存失败，请稍后重试");
        } catch (StorageException ex) {
            // 文件已写入但元数据失败：删掉文件，避免留下无法识别的孤儿对象
            removeQuietly(storedName);
            log.error("写入票据元数据失败 id={}", id, ex);
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "票据保存失败，请稍后重试");
        } catch (IOException ex) {
            removeQuietly(storedName);
            log.error("关闭票据元数据流失败 id={}", id, ex);
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "票据保存失败，请稍后重试");
        }

        log.info("票据上传成功 storage={} id={} name={} size={} uploader={}",
                storage.description(), id, originalName, meta.getSize(), user.getId());
        return toVO(meta);
    }

    @Override
    public FileVO meta(String id) {
        Meta meta = readMeta(id);
        assertReadable(meta);
        return toVO(meta);
    }

    @Override
    public StoredFile load(String id) {
        Meta meta = readMeta(id);
        assertReadable(meta);
        try {
            if (!storage.exists(meta.getStoredName())) {
                throw BusinessException.notFound("票据文件不存在或已被清理");
            }
            InputStream content = storage.get(meta.getStoredName());
            return new StoredFile(toVO(meta), new InputStreamResource(content));
        } catch (StorageNotFoundException ex) {
            throw BusinessException.notFound("票据文件不存在或已被清理");
        } catch (StorageException ex) {
            log.error("读取票据对象失败 id={}", id, ex);
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "票据读取失败，请稍后重试");
        }
    }

    /**
     * 删除票据：只有上传人本人或管理员可以删；已被结项单引用的文件只“从表单移除”，
     * 不真正删除，避免把历史结项单的票据一起删掉。
     */
    @Override
    public boolean delete(String id) {
        Meta meta = readMeta(id);
        assertDeletable(meta);

        String url = "/api/files/" + id;
        long referenced = settlementMapper.countByAttachmentUrl(url);
        if (referenced > 0) {
            log.info("票据已被结项单引用，跳过删除 id={} refs={}", id, referenced);
            return false;
        }

        try {
            storage.remove(meta.getStoredName());
        } catch (StorageException ex) {
            log.error("删除票据对象失败 id={}", id, ex);
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "票据删除失败，请稍后重试");
        }
        // 文件已删除；元数据删除失败只记日志，避免文件已消失却向前端报错
        try {
            storage.remove(metaKey(id));
        } catch (StorageException ex) {
            log.warn("删除票据元数据失败 id={}，等待下次清理", id, ex);
        }
        log.info("票据已删除 storage={} id={}", storage.description(), id);
        return true;
    }

    private void assertDeletable(Meta meta) {
        LoginUser user = UserContext.require();
        if (user.isAdmin()) {
            return;
        }
        if (!Objects.equals(meta.getUploaderId(), user.getId())) {
            throw BusinessException.forbidden("只能删除自己上传的票据");
        }
    }

    /**
     * 权限：上传人本人、审核员、管理员可读。
     * 审核员需要查看所指导社团学生的票据，这里不再按社团细分（文件本身不携带社团信息）。
     */
    private void assertReadable(Meta meta) {
        LoginUser user = UserContext.require();
        if (user.isAdmin() || user.isReviewer()) {
            return;
        }
        if (!Objects.equals(meta.getUploaderId(), user.getId())) {
            throw BusinessException.forbidden("无权查看该票据");
        }
    }

    private Meta readMeta(String id) {
        if (id == null || !ID_PATTERN.matcher(id).matches()) {
            throw BusinessException.notFound("票据不存在");
        }
        try {
            if (!storage.exists(metaKey(id))) {
                throw BusinessException.notFound("票据不存在或已被清理");
            }
            try (InputStream in = storage.get(metaKey(id))) {
                Meta meta = objectMapper.readValue(in, Meta.class);
                validateStoredName(id, meta.getStoredName());
                return meta;
            }
        } catch (StorageNotFoundException ex) {
            throw BusinessException.notFound("票据不存在或已被清理");
        } catch (StorageException ex) {
            log.error("读取票据元数据失败 id={}", id, ex);
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "票据信息读取失败，请稍后重试");
        } catch (IOException ex) {
            log.error("解析票据元数据失败 id={}", id, ex);
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "票据信息读取失败，请稍后重试");
        }
    }

    /** 元数据也可能被篡改：storedName 必须是 receipts/{id}.xxx，不能带多余路径 */
    private void validateStoredName(String id, String storedName) {
        String expectedPrefix = KEY_PREFIX + id + ".";
        if (storedName == null
                || !storedName.startsWith(expectedPrefix)
                || storedName.contains("\\")
                || storedName.substring(expectedPrefix.length()).contains("/")) {
            throw BusinessException.notFound("票据信息已损坏");
        }
    }

    private String metaKey(String id) {
        return KEY_PREFIX + id + ".json";
    }

    private FileVO toVO(Meta meta) {
        FileVO vo = new FileVO();
        vo.setId(meta.getId());
        vo.setName(meta.getOriginalName());
        vo.setUrl("/api/files/" + meta.getId());
        vo.setPreviewUrl("/api/files/" + meta.getId());
        vo.setDownloadUrl("/api/files/" + meta.getId() + "/download");
        vo.setContentType(meta.getContentType());
        vo.setSize(meta.getSize());
        vo.setImage(meta.getContentType() != null && meta.getContentType().startsWith("image/"));
        try {
            vo.setUploadedAt(LocalDateTime.parse(meta.getUploadedAt()));
        } catch (DateTimeParseException | NullPointerException ignored) {
            vo.setUploadedAt(null);
        }
        return vo;
    }

    /** 去掉路径、控制字符，只保留可展示的文件名；对象键永远使用随机 id，不使用它 */
    private String cleanOriginalName(String raw) {
        if (raw == null || raw.isBlank()) {
            return "票据";
        }
        String name = raw.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[\\r\\n\\t\\u0000-\\u001f]", "").trim();
        if (name.isBlank()) {
            return "票据";
        }
        if (name.length() > 120) {
            // 保留扩展名，截断文件名主体
            String ext = extensionOf(name);
            int keep = Math.max(0, 120 - ext.length() - 1);
            name = name.substring(0, keep) + (ext.isEmpty() ? "" : "." + ext);
        }
        return name;
    }

    private String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String canonicalExt(String ext) {
        return "jpeg".equals(ext) ? "jpg" : ext;
    }

    /**
     * 读取文件头做魔数校验，然后返回「文件头 + 剩余内容」的完整流。
     *
     * <p>MultipartFile 的输入流在不同容器下可能只能读一次，因此这里只调用一次
     * {@code getInputStream()}，把已读出的头部字节与剩余流用 {@link SequenceInputStream}
     * 拼回完整内容，保证后续写入 MinIO 的仍是原文件，不会变成 0 字节。
     */
//    private InputStream openVerifiedStream(MultipartFile file, String ext) {
//        InputStream in = null;
//        try {
//            in = file.getInputStream();
//            byte[] head = new byte[12];
//            int n = in.readNBytes(head, 0, head.length);
//            if (!matchesMagic(head, n, ext)) {
//                closeQuietly(in);
//                throw BusinessException.paramError("文件内容与扩展名不匹配，请上传真实的图片或 PDF");
//            }
//            return new SequenceInputStream(new ByteArrayInputStream(head, 0, n), in);
//        } catch (IOException ex) {
//            closeQuietly(in);
//            throw new BusinessException(ResultCode.SYSTEM_ERROR, "票据读取失败，请稍后重试");
//        }
//    }

    private InputStream openVerifiedStream(MultipartFile file, String ext) {
        InputStream in = null;
        try {
            in = file.getInputStream();
            byte[] head = new byte[12];
            int n = in.readNBytes(head, 0, head.length);
            if (!matchesMagic(head, n, ext)) {
                closeQuietly(in);
                throw BusinessException.paramError("文件内容与扩展名不匹配，请上传真实的图片或 PDF");
            }
            // 拼接流
            InputStream seq = new SequenceInputStream(new ByteArrayInputStream(head, 0, n), in);
            // 包装一层，close时同时关闭原始in
            return new FilterInputStream(seq) {
                @Override
                public void close() throws IOException {
                    super.close();
                    in.close();
                }
            };
        } catch (IOException ex) {
            closeQuietly(in);
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "票据读取失败，请稍后重试");
        }
    }

    /**
     * 魔数校验，通过文件魔数（Magic Number，文件头部固定标记字节）**判断文件真实类型，不是靠后缀名。
     *
     * @param head 读取到的文件头部字节数组
     * @param n 实际读到的字节数量（防止数组越界）
     * @param ext 要校验的文件类型（jpg/png/gif/webp/pdf）
     * @return true = 头部符合该类型魔数
     */
    private boolean matchesMagic(byte[] head, int n, String ext) {
        return switch (ext) {
            case "jpg", "jpeg" -> n >= 3
                    && unsigned(head[0]) == 0xFF && unsigned(head[1]) == 0xD8 && unsigned(head[2]) == 0xFF;
            case "png" -> n >= 8
                    && unsigned(head[0]) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G'
                    && head[4] == 0x0D && head[5] == 0x0A && head[6] == 0x1A && head[7] == 0x0A;
            case "gif" -> n >= 4
                    && head[0] == 'G' && head[1] == 'I' && head[2] == 'F' && head[3] == '8';
            case "webp" -> n >= 12
                    && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                    && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P';
            case "pdf" -> n >= 5
                    && head[0] == '%' && head[1] == 'P' && head[2] == 'D' && head[3] == 'F' && head[4] == '-';
            default -> false;
        };
    }

    private void closeQuietly(InputStream in) {
        if (in == null) {
            return;
        }
        try {
            in.close();
        } catch (IOException ex) {
            log.debug("关闭文件流失败: {}", ex.getMessage());
        }
    }

    private int unsigned(byte b) {
        return b & 0xFF;
    }

    private void removeQuietly(String key) {
        try {
            storage.remove(key);
        } catch (RuntimeException ex) {
            log.warn("清理对象存储失败 key={}", key, ex);
        }
    }

    /** 元数据对象结构（存 MinIO，不映射数据库） */
    @Data
    public static class Meta {
        private String id;
        private String storedName;
        private String originalName;
        private String contentType;
        private long size;
        private Long uploaderId;
        private String uploaderName;
        private String uploadedAt;
    }
}
