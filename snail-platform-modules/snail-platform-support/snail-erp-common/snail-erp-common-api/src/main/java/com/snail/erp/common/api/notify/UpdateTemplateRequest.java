package com.snail.erp.common.api.notify;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 更新模板头请求；仅允许修改名称，编码/通道/分类不可变。
 *
 * @param name 模板展示名
 * @param version 乐观锁版本号
 */
public record UpdateTemplateRequest(
        @NotBlank @Size(max = 128) String name,
        @NotNull Integer version) {
}
