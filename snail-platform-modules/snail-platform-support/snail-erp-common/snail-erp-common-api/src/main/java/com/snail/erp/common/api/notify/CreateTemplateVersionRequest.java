package com.snail.erp.common.api.notify;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/**
 * 创建模板新草稿版本请求（versionNo 由服务端按当前最大版本 +1 生成）。
 *
 * @param variableSchema 变量 schema JSON 字符串，可为空（空表示不限制变量集合）
 * @param contents 多语言内容，必须包含默认语言
 */
public record CreateTemplateVersionRequest(
        String variableSchema,
        @NotEmpty @Valid List<TemplateContentRequest> contents) {
}
