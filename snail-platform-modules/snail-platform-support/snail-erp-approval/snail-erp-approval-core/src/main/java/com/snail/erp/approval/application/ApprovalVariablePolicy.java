package com.snail.erp.approval.application;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.util.JsonUtils;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** 审批流程变量白名单与规模限制。 */
@Component
public class ApprovalVariablePolicy {

    private static final int MAX_KEYS = 32;
    private static final int MAX_STRING_LENGTH = 1024;
    private static final int MAX_LIST_SIZE = 50;
    private static final int MAX_JSON_BYTES = 32 * 1024;
    private static final Pattern KEY = Pattern.compile("[A-Za-z][A-Za-z0-9_]{1,63}");
    private static final Pattern SENSITIVE = Pattern.compile(
            "(?i)(password|passwd|secret|token|idcard|id_card|bankcard|bank_card|mobile|phone|email|address)");
    private static final Set<String> RESERVED = Set.of(
            "initiator", "tenantId", "instanceId", "system", "businessKey", "businessType", "modelKey", "processInstanceId");

    public Map<String, Object> validateAndCopy(Map<String, Object> variables) {
        if (variables == null || variables.isEmpty()) {
            return Map.of();
        }
        if (variables.size() > MAX_KEYS) {
            throw BizException.badRequest("approval.error.variable_count");
        }
        for (Map.Entry<String, Object> entry : variables.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (key == null || !KEY.matcher(key).matches() || RESERVED.contains(key) || SENSITIVE.matcher(key).find()) {
                throw BizException.badRequest("approval.error.variable_key");
            }
            checkValue(value);
        }
        try {
            if (JsonUtils.toJson(variables).getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_JSON_BYTES) {
                throw BizException.badRequest("approval.error.variable_size");
            }
        } catch (BizException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw BizException.badRequest("approval.error.variable_invalid");
        }
        return new java.util.LinkedHashMap<>(variables);
    }

    private void checkValue(Object value) {
        if (value instanceof String string) {
            if (string.length() > MAX_STRING_LENGTH) {
                throw BizException.badRequest("approval.error.variable_string_size");
            }
            return;
        }
        if (value instanceof Integer || value instanceof Long || value instanceof Double
                || value instanceof BigDecimal || value instanceof Boolean) {
            if (value instanceof Double number && (!Double.isFinite(number))) {
                throw BizException.badRequest("approval.error.variable_invalid");
            }
            return;
        }
        if (value instanceof List<?> list) {
            if (list.size() > MAX_LIST_SIZE) {
                throw BizException.badRequest("approval.error.variable_list_size");
            }
            for (Object item : list) {
                if (!(item instanceof String string) || string.length() > MAX_STRING_LENGTH) {
                    throw BizException.badRequest("approval.error.variable_type");
                }
            }
            return;
        }
        throw BizException.badRequest("approval.error.variable_type");
    }
}
