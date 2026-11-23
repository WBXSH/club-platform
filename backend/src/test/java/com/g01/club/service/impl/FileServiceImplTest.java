package com.g01.club.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.g01.club.common.BusinessException;
import com.g01.club.common.ResultCode;
import com.g01.club.mapper.SettlementMapper;
import com.g01.club.security.LoginUser;
import com.g01.club.security.UserContext;
import com.g01.club.service.FileService;
import com.g01.club.service.storage.ObjectStorage;
import com.g01.club.service.storage.StorageNotFoundException;
import com.g01.club.vo.FileVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 票据服务单元测试：用内存 ObjectStorage 替代 MinIO，验证业务逻辑。
 *
 * <p>覆盖：扩展名/文件头校验、原始文件名清洗、元数据对象、权限、路径穿越防护、PDF。
 * MinIO 客户端本身的连通性由真实集成测试（scripts/file-upload-test.mjs + 本地 MinIO）覆盖。
 */
class FileServiceImplTest {

    private MemoryStorage storage;
    private SettlementMapper settlementMapper;
    private FileServiceImpl service;

    private static final byte[] PNG = new byte[]{
            (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4
    };

    @BeforeEach
    void setUp() {
        storage = new MemoryStorage();
        settlementMapper = mock(SettlementMapper.class);
        when(settlementMapper.countByAttachmentUrl(anyString())).thenReturn(0L);
        service = new FileServiceImpl(new ObjectMapper(), storage, settlementMapper, 1024 * 1024);
        service.init();
        UserContext.set(new LoginUser(1L, "student01", "张三", "STUDENT", 1L));
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void 上传PNG后文件与元数据都写入对象存储且可读取() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "票据.png", "image/png", PNG);

        FileVO vo = service.upload(file);

        assertThat(vo.getId()).matches("[a-f0-9]{32}");
        assertThat(vo.getUrl()).isEqualTo("/api/files/" + vo.getId());
        assertThat(vo.getDownloadUrl()).isEqualTo("/api/files/" + vo.getId() + "/download");
        assertThat(vo.getName()).isEqualTo("票据.png");
        assertThat(vo.isImage()).isTrue();
        assertThat(vo.getSize()).isEqualTo(PNG.length);
        assertThat(storage.objects).containsKeys(
                "receipts/" + vo.getId() + ".png",
                "receipts/" + vo.getId() + ".json");

        FileService.StoredFile stored = service.load(vo.getId());
        try (InputStream in = stored.resource().getInputStream()) {
            assertThat(in.readAllBytes()).isEqualTo(PNG);
        }
        assertThat(service.meta(vo.getId()).getName()).isEqualTo("票据.png");
    }

    @Test
    void 魔数校验只读一次流不会导致上传空文件() throws Exception {
        // 模拟 StandardServletMultipartResolver：第二次 getInputStream() 拿到的是空流
        OneShotMultipartFile file = new OneShotMultipartFile("file", "receipt.png", "image/png", PNG);

        FileVO vo = service.upload(file);

        assertThat(vo.getSize()).isEqualTo(PNG.length);
        try (InputStream in = service.load(vo.getId()).resource().getInputStream()) {
            assertThat(in.readAllBytes()).isEqualTo(PNG);
        }
    }

    @Test
    void 删除未被引用的票据会同时删除文件与元数据() {
        FileVO vo = service.upload(new MockMultipartFile("file", "待删除.png", "image/png", PNG));

        assertThat(service.delete(vo.getId())).isTrue();

        assertThat(storage.objects).doesNotContainKeys(
                "receipts/" + vo.getId() + ".png",
                "receipts/" + vo.getId() + ".json");
        assertThatThrownBy(() -> service.meta(vo.getId()))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ResultCode.NOT_FOUND.getCode()));
    }

    @Test
    void 已被结项单引用的票据不删除只从表单移除() {
        FileVO vo = service.upload(new MockMultipartFile("file", "已引用.png", "image/png", PNG));
        when(settlementMapper.countByAttachmentUrl("/api/files/" + vo.getId())).thenReturn(1L);

        assertThat(service.delete(vo.getId())).isFalse();

        assertThat(storage.objects).containsKeys(
                "receipts/" + vo.getId() + ".png",
                "receipts/" + vo.getId() + ".json");
        assertThat(service.meta(vo.getId()).getName()).isEqualTo("已引用.png");
    }

    @Test
    void 其他学生不能删除他人的票据() {
        FileVO vo = service.upload(new MockMultipartFile("file", "票据.png", "image/png", PNG));

        UserContext.set(new LoginUser(2L, "student02", "李四", "STUDENT", 2L));

        assertThatThrownBy(() -> service.delete(vo.getId()))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ResultCode.FORBIDDEN.getCode()));
        assertThat(storage.objects).containsKey("receipts/" + vo.getId() + ".png");
    }

    @Test
    void 上传PDF后可读取且不作为图片预览() throws Exception {
        byte[] pdf = "%PDF-1.4\n% G01 test invoice\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile file = new MockMultipartFile("file", "invoice.pdf", "application/pdf", pdf);

        FileVO vo = service.upload(file);

        assertThat(vo.getContentType()).isEqualTo("application/pdf");
        assertThat(vo.isImage()).isFalse();
        FileService.StoredFile stored = service.load(vo.getId());
        assertThat(stored.meta().getName()).isEqualTo("invoice.pdf");
        try (InputStream in = stored.resource().getInputStream()) {
            assertThat(in.readAllBytes()).isEqualTo(pdf);
        }
    }

    @Test
    void 扩展名与文件头不一致时拒绝上传() {
        MockMultipartFile fake = new MockMultipartFile("file", "伪造.png", "image/png",
                "<html><script>alert(1)</script></html>".getBytes());

        assertThatThrownBy(() -> service.upload(fake))
                .isInstanceOfSatisfying(BusinessException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo(ResultCode.PARAM_ERROR.getCode());
                    assertThat(ex.getMessage()).contains("不匹配");
                });
        assertThat(storage.objects).isEmpty();
    }

    @Test
    void 不在白名单的扩展名被拒绝() {
        MockMultipartFile svg = new MockMultipartFile("file", "x.svg", "image/svg+xml",
                "<svg></svg>".getBytes());

        assertThatThrownBy(() -> service.upload(svg))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getMessage()).contains("仅支持"));
    }

    @Test
    void 路径穿越文件名只保留最后一段() {
        MockMultipartFile file = new MockMultipartFile("file", "../../evil.png", "image/png", PNG);

        FileVO vo = service.upload(file);

        assertThat(vo.getName()).isEqualTo("evil.png");
        assertThat(storage.objects).containsKey("receipts/" + vo.getId() + ".png");
    }

    @Test
    void 学生不能读取他人上传的票据() {
        FileVO vo = service.upload(new MockMultipartFile("file", "票据.png", "image/png", PNG));

        UserContext.set(new LoginUser(2L, "student02", "李四", "STUDENT", 2L));

        assertThatThrownBy(() -> service.meta(vo.getId()))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ResultCode.FORBIDDEN.getCode()));
        assertThatThrownBy(() -> service.load(vo.getId()))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ResultCode.FORBIDDEN.getCode()));
    }

    @Test
    void 审核员与管理员可以读取() {
        FileVO vo = service.upload(new MockMultipartFile("file", "票据.png", "image/png", PNG));

        UserContext.set(new LoginUser(7L, "teacher01", "王老师", "REVIEWER", 1L));
        assertThat(service.meta(vo.getId()).getId()).isEqualTo(vo.getId());

        UserContext.set(new LoginUser(10L, "admin01", "团委", "ADMIN", null));
        assertThat(service.meta(vo.getId()).getId()).isEqualTo(vo.getId());
    }

    @Test
    void 非法文件ID不能用于路径穿越() {
        assertThatThrownBy(() -> service.meta("../application.yml"))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ResultCode.NOT_FOUND.getCode()));
        assertThatThrownBy(() -> service.load("../../etc/passwd"))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(ResultCode.NOT_FOUND.getCode()));
    }

    /** 只允许读取一次的 MultipartFile，用于复现“魔数校验消耗流”问题 */
    static class OneShotMultipartFile extends MockMultipartFile {
        private final InputStream content;
        private boolean opened;

        OneShotMultipartFile(String name, String originalFilename, String contentType, byte[] bytes) {
            super(name, originalFilename, contentType, bytes);
            this.content = new ByteArrayInputStream(bytes);
        }

        @Override
        public InputStream getInputStream() {
            if (opened) {
                return new ByteArrayInputStream(new byte[0]);
            }
            opened = true;
            return content;
        }
    }

    /** 内存对象存储：模拟 put/get/exists/remove，足够覆盖业务层 */
    static class MemoryStorage implements ObjectStorage {
        final Map<String, byte[]> objects = new ConcurrentHashMap<>();

        @Override
        public void put(String key, InputStream content, long size, String contentType) {
            try {
                objects.put(key, content.readAllBytes());
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        }

        @Override
        public InputStream get(String key) {
            byte[] bytes = objects.get(key);
            if (bytes == null) {
                throw new StorageNotFoundException("not found: " + key);
            }
            return new ByteArrayInputStream(bytes);
        }

        @Override
        public boolean exists(String key) {
            return objects.containsKey(key);
        }

        @Override
        public void remove(String key) {
            objects.remove(key);
        }

        @Override
        public String description() {
            return "memory://test";
        }
    }
}
