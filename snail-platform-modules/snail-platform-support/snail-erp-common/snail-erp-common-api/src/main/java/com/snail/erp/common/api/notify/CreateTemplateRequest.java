package com.snail.erp.common.api.notify;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 创建通知模板头请求。
 *
 * @param templateCode 模板编码，创建后不可变
 * @param channel 通道，P0 仅 IN_APP，缺省 IN_APP
 * @param category 通知分类，缺省 BUSINESS，创建后不可变
 * @param name 模板展示名
 */
public record CreateTemplateRequest(
        @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,63}$") String templateCode,
        @Size(max = 16) String channel,
        @Size(max = 32) @Pattern(regexp = "^[A-Z][A-Z0-9_]{0,31}$") String category,
        @NotBlank @Size(max = 128) String name) {
}
