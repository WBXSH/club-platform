package com.g01.club.service.storage;

import java.io.InputStream;

/**
 * 对象存储抽象。
 *
 * <p>业务层只依赖这个接口：本地开发、测试、生产都可以换成不同实现；
 * 当前唯一实现是 {@link MinioObjectStorage}，票据文件与元数据都存放在 MinIO bucket 中，
 * 不再写入服务器本地目录。
 */
public interface ObjectStorage {

    /** 写入对象（调用方负责关闭 content） */
    void put(String key, InputStream content, long size, String contentType);

    /** 读取对象；返回的流由调用方关闭 */
    InputStream get(String key);

    /** 判断对象是否存在 */
    boolean exists(String key);

    /** 删除对象（不存在时静默成功） */
    void remove(String key);

    /** 便于日志/健康检查展示的存储描述 */
    String description();
}
