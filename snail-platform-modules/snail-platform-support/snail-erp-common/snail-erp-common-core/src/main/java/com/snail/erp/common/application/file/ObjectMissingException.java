package com.snail.erp.common.application.file;

/**
 * 对象存储中不存在目标对象时抛出，由文件服务映射为内容校验失败。
 */
public class ObjectMissingException extends RuntimeException {

    /**
     * 创建对象不存在异常。
     *
     * @param message 说明信息，不包含对象 Key
     */
    public ObjectMissingException(String message) {
        super(message);
    }
}
