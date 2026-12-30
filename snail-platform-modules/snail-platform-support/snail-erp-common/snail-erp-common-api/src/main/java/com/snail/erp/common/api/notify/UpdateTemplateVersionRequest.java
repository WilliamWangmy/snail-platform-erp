package com.snail.erp.common.api.notify;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/**
 * 修改 DRAFT 模板版本请求；整体替换变量 schema 与多语言内容。
 *
 * @param variableSchema 变量 schema JSON 字符串，可为空
 * @param contents 多语言内容，必须包含默认语言
 */
public record UpdateTemplateVersionRequest(
        String variableSchema,
        @NotEmpty @Valid List<TemplateContentRequest> contents) {
}
