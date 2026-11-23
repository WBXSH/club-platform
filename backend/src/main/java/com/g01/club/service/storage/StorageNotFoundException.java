package com.g01.club.service.storage;

/**
 * 对象不存在。业务层据此返回 40400，而不是 50000。
 */
public class StorageNotFoundException extends StorageException {

    private static final long serialVersionUID = 1L;

    public StorageNotFoundException(String message) {
        super(message);
    }

    public StorageNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}
