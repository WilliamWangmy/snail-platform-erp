package com.snail.platform.iam.application.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * IAM 审计摘要 JSON 字符串转义工具，防止动态值破坏 JSON 结构或注入额外字段。
 */
public final class IamAuditJson {

    /** 线程安全的对象映射器，仅用于字符串转义。 */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private IamAuditJson() {
    }

    /**
     * 转义 JSON 字符串字面量内部内容（不含首尾引号）。
     *
     * @param value 原始值，空值按空串处理
     * @return 可直接放入双引号之间的转义内容
     */
    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        try {
            String quoted = MAPPER.writeValueAsString(value);
            return quoted.substring(1, quoted.length() - 1);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("audit detail string escaping failed", ex);
        }
    }
}
