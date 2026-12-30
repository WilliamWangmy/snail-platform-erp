package com.snail.erp.common.api.file;

import jakarta.validation.constraints.Pattern;

/**
 * 完成上传确认请求；请求体可省略，sha256 仅作可选客户端声明，P0 不作为安全或去重依据。
 *
 * @param sha256 可选客户端声明的 SHA-256 十六进制摘要
 */
public record CompleteUploadRequest(
        @Pattern(regexp = "^[a-fA-F0-9]{64}$", message = "sha256 必须为 64 位十六进制字符串")
        String sha256) {
}
