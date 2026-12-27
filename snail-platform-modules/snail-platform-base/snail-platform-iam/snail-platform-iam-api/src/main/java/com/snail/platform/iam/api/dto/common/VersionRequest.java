package com.snail.platform.iam.api.dto.common;

import jakarta.validation.constraints.NotNull;

/**
 * 可写更新通用版本请求；配合乐观锁冲突检测（409 IAM_VERSION_CONFLICT）。
 *
 * @param version 当前记录版本号，必须与读取时一致
 */
public record VersionRequest(@NotNull Integer version) {
}
