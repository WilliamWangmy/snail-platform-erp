package com.snail.erp.common.api.file;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 初始化上传请求；仅登记声明信息，不包含文件正文。
 *
 * @param originalName 原始文件名（含扩展名）
 * @param sizeBytes 声明文件大小（字节）
 * @param contentType 声明 Media Type
 * @param sha256 可选客户端声明的 SHA-256 十六进制摘要；P0 仅登记，不作为安全或去重依据
 */
public record InitUploadRequest(
        @NotBlank(message = "originalName 不能为空")
        @Size(max = 255, message = "originalName 长度不能超过 255")
        String originalName,
        @NotNull(message = "sizeBytes 不能为空")
        @Positive(message = "sizeBytes 必须大于 0")
        Long sizeBytes,
        @NotBlank(message = "contentType 不能为空")
        @Size(max = 128, message = "contentType 长度不能超过 128")
        String contentType,
        @Pattern(regexp = "^[a-fA-F0-9]{64}$", message = "sha256 必须为 64 位十六进制字符串")
        String sha256) {

    /**
     * 兼容不带摘要声明的三参数构造，供内部调用与测试使用。
     *
     * @param originalName 原始文件名（含扩展名）
     * @param sizeBytes 声明文件大小（字节）
     * @param contentType 声明 Media Type
     */
    public InitUploadRequest(String originalName, Long sizeBytes, String contentType) {
        this(originalName, sizeBytes, contentType, null);
    }
}
