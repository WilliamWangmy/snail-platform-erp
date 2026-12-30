package com.snail.erp.approval.infrastructure.flowable;

import com.snail.erp.approval.application.ApprovalBpmnValidator;
import com.snail.platform.framework.core.error.BizException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 将设计器保存的 handlerKey 扩展属性改写为受控表达式。
 * 原始模型 XML 仍保留可移植的 handlerKey，部署到引擎的 XML 只调用审批模块内部桥。
 */
@Component
public class ApprovalBpmnDeployTransformer {

    private static final Pattern SERVICE_TASK = Pattern.compile(
            "<(?:[A-Za-z_][A-Za-z0-9_]*:)?serviceTask\\b[^>]*>", Pattern.DOTALL);
    private static final Pattern HANDLER_ATTR = Pattern.compile(
            "\\s+[A-Za-z_][A-Za-z0-9_]*:handlerKey\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')");
    private static final Pattern SAFE_HANDLER = Pattern.compile("[A-Za-z][A-Za-z0-9_.-]{0,95}");

    private final ApprovalServiceTaskBridge bridge;
    private final ApprovalBpmnValidator validator;

    public ApprovalBpmnDeployTransformer(ApprovalServiceTaskBridge bridge, ApprovalBpmnValidator validator) {
        this.bridge = bridge;
        this.validator = validator;
    }

    /** 校验并返回部署用 XML。 */
    public String transform(String xml) {
        validator.validate(xml);
        Matcher tasks = SERVICE_TASK.matcher(xml);
        StringBuffer transformed = new StringBuffer();
        while (tasks.find()) {
            String tag = tasks.group();
            Matcher handler = HANDLER_ATTR.matcher(tag);
            if (!handler.find()) {
                throw BizException.badRequest("approval.error.bpmn_handler");
            }
            String key = handler.group(1) != null ? handler.group(1) : handler.group(2);
            if (key == null || !SAFE_HANDLER.matcher(key).matches() || !bridge.supports(key)) {
                throw BizException.badRequest("approval.error.bpmn_handler");
            }
            String replacement = " flowable:expression=\"${approvalServiceTask.invoke(execution, '" + key + "')}\"";
            String newTag = handler.replaceFirst(Matcher.quoteReplacement(replacement));
            tasks.appendReplacement(transformed, Matcher.quoteReplacement(newTag));
        }
        tasks.appendTail(transformed);
        return transformed.toString();
    }
}
