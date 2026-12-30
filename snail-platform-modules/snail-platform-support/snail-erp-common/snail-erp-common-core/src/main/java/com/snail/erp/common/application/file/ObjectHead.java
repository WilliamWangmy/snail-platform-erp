package com.snail.erp.common.application.file;

/**
 * 对象存储 HEAD 结果，仅暴露校验所需字段。
 *
 * @param contentLength 实际对象大小（字节）
 * @param contentType 对象存储中的 Media Type
 */
public record ObjectHead(long contentLength, String contentType) {
}
