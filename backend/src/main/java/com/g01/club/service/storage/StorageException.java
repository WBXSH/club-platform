package com.g01.club.service.storage;

/**
 * 对象存储访问失败（网络、鉴权、bucket 不存在等）。
 */
public class StorageException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public StorageException(String message) {
        super(message);
    }

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
