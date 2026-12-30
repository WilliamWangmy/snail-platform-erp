package com.snail.erp.approval.infrastructure.flowable;

import com.snail.erp.approval.api.spi.ApprovalServiceHandler;
import com.snail.erp.approval.application.ApprovalVariablePolicy;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.flowable.engine.delegate.DelegateExecution;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 受控服务节点桥。BPMN 仅允许调用已注册的 {@link ApprovalServiceHandler}，
 * 变量出入均经过类型与大小策略，不向流程暴露任意类或脚本执行能力。
 */
@Component
public class ApprovalServiceTaskBridge {

    private static final Set<String> INTERNAL_VARIABLES = Set.of(
            "initiator", "tenantId", "instanceId", "businessType", "businessKey",
            "approvalAction", "approvalOutcome");

    private final ObjectProvider<List<ApprovalServiceHandler>> handlers;
    private final ApprovalVariablePolicy variablePolicy;

    public ApprovalServiceTaskBridge(ObjectProvider<List<ApprovalServiceHandler>> handlers,
                                     ApprovalVariablePolicy variablePolicy) {
        this.handlers = handlers;
        this.variablePolicy = variablePolicy;
    }

    /** 是否存在指定 handlerKey 的处理器。 */
    public boolean supports(String handlerKey) {
        return find(handlerKey) != null;
    }

    /** Flowable 表达式入口：由受控服务节点调用。 */
    public void invoke(DelegateExecution execution, String handlerKey) {
        ApprovalServiceHandler handler = find(handlerKey);
        if (handler == null) {
            throw new IllegalStateException("approval service handler not registered: " + handlerKey);
        }
        long tenantId = number(execution.getVariable("tenantId"), -1L);
        String instanceId = text(execution.getVariable("instanceId"));
        if (instanceId == null) {
            instanceId = execution.getProcessInstanceBusinessKey();
        }
        if (tenantId <= 0 || instanceId == null) {
            throw new IllegalStateException("approval service task is missing tenant or instance context");
        }
        Map<String, Object> input = new LinkedHashMap<>();
        for (Object name : execution.getVariableNames()) {
            String key = String.valueOf(name);
            if (!INTERNAL_VARIABLES.contains(key) && !key.startsWith("_")) {
                input.put(key, execution.getVariable(key));
            }
        }
        Map<String, Object> output = handler.handle(tenantId, instanceId, input);
        if (output == null || output.isEmpty()) {
            return;
        }
        Map<String, Object> safe = variablePolicy.validateAndCopy(output);
        for (Map.Entry<String, Object> entry : safe.entrySet()) {
            if (!INTERNAL_VARIABLES.contains(entry.getKey()) && !entry.getKey().startsWith("_")) {
                execution.setVariable(entry.getKey(), entry.getValue());
            }
        }
    }

    private ApprovalServiceHandler find(String handlerKey) {
        if (handlerKey == null || handlerKey.isBlank()) {
            return null;
        }
        List<ApprovalServiceHandler> list = handlers.getIfAvailable();
        if (list == null) {
            return null;
        }
        for (ApprovalServiceHandler handler : list) {
            if (handlerKey.equals(handler.handlerKey())) {
                return handler;
            }
        }
        return null;
    }

    private static long number(Object value, long fallback) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return value == null ? fallback : Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static String text(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }
}
