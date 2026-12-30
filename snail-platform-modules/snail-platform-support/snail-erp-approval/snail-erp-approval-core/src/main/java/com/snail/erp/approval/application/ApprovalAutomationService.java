package com.snail.erp.approval.application;

import com.snail.erp.approval.infrastructure.flowable.ApprovalEngineGateway;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.MathContext;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * 自动流转载荷：实例进入用户任务后执行自动审批条件、空审批人策略，
 * 在引擎任务推进后继续处理后续可自动流转的节点。
 */
@Service
public class ApprovalAutomationService {

    private static final int MAX_STEPS = 32;

    private final ApprovalJdbc store;
    private final ApprovalEngineGateway gateway;
    private final ObjectProvider<ApprovalInstanceService> instancesProvider;
    private final ObjectProvider<ApprovalCcService> ccProvider;
    private final String defaultAdminUserId;

    public ApprovalAutomationService(ApprovalJdbc store, ApprovalEngineGateway gateway,
                                     ObjectProvider<ApprovalInstanceService> instancesProvider,
                                     ObjectProvider<ApprovalCcService> ccProvider,
                                     @Value("${snail.approval.empty-approver-admin-user-id:}") String defaultAdminUserId) {
        this.store = store;
        this.gateway = gateway;
        this.instancesProvider = instancesProvider;
        this.ccProvider = ccProvider;
        this.defaultAdminUserId = defaultAdminUserId;
    }

    /**
     * 推进当前实例上可自动处理的任务，返回推进后的实例状态。
     * 调用方必须在模块事务内调用，以便自动通过与业务动作保持同一事务边界。
     */
    public String advance(long tenantId, long instanceId, String processInstanceId) {
        ApprovalInstanceService instances = instancesProvider.getObject();
        if (processInstanceId == null) {
            return String.valueOf(instances.requireInstance(tenantId, instanceId).get("status"));
        }
        Map<String, Map<String, String>> nodes = nodeExtensions(tenantId, instanceId);
        String finishAction = "AUTO_APPROVE";
        String finishReason = "满足自动审批条件自动通过";
        for (int step = 0; step < MAX_STEPS; step++) {
            if (!gateway.isRunning(processInstanceId)) {
                break;
            }
            List<Map<String, Object>> tasks = gateway.activeTasks(processInstanceId);
            if (tasks.isEmpty()) {
                break;
            }
            // 节点一进入即处理抄送配置；幂等写入，自动流转与人工办理均覆盖。
            ccProvider.getObject().applyActiveNodeCc(tenantId, instanceId, processInstanceId);
            Map<String, Object> variables = gateway.variables(processInstanceId);
            boolean acted = false;
            for (Map<String, Object> task : tasks) {
                String taskId = String.valueOf(task.get("id"));
                String taskKey = String.valueOf(task.get("taskDefinitionKey"));
                String taskName = String.valueOf(task.get("name"));
                if (hasPendingAdhoc(tenantId, taskId)) {
                    continue;
                }
                Map<String, String> attrs = nodes.get(taskKey);
                if (attrs == null) {
                    continue;
                }
                String condition = attrs.get("autoApproveCondition");
                if (condition != null && evaluate(condition, variables)) {
                    gateway.complete(taskId, Map.of("approvalAction", "APPROVE"));
                    instances.writeRecord(tenantId, instanceId, taskId, taskKey, taskName, "AUTO_APPROVE",
                            "system", "系统", null, "满足自动审批条件：" + condition, null, null);
                    finishAction = "AUTO_APPROVE";
                    finishReason = "满足自动审批条件自动通过";
                    acted = true;
                    break;
                }
                if (task.get("assignee") != null || gateway.hasCandidate(taskId)) {
                    continue;
                }
                String policy = attrs.get("emptyApproverPolicy");
                if ("AUTO_APPROVE".equalsIgnoreCase(policy)) {
                    gateway.complete(taskId, Map.of("approvalAction", "APPROVE"));
                    instances.writeRecord(tenantId, instanceId, taskId, taskKey, taskName, "AUTO_APPROVE",
                            "system", "系统", null, "空审批人策略自动通过", null, null);
                    finishAction = "EMPTY_APPROVER_AUTO";
                    finishReason = "空审批人策略自动通过";
                    acted = true;
                    break;
                }
                if ("REJECT".equalsIgnoreCase(policy)) {
                    instances.writeRecord(tenantId, instanceId, taskId, taskKey, taskName, "EMPTY_APPROVER_REJECT",
                            "system", "系统", null, "空审批人策略自动驳回", null, null);
                    gateway.deleteProcessInstance(processInstanceId, "空审批人策略自动驳回");
                    instances.finalizeInstance(tenantId, instanceId, "REJECTED", "EMPTY_APPROVER_REJECT",
                            "空审批人策略自动驳回", "system", "系统");
                    return String.valueOf(instances.requireInstance(tenantId, instanceId).get("status"));
                }
                if ("TO_ADMIN".equalsIgnoreCase(policy) && defaultAdminUserId != null && !defaultAdminUserId.isBlank()) {
                    gateway.setAssignee(taskId, defaultAdminUserId);
                    instances.writeRecord(tenantId, instanceId, taskId, taskKey, taskName, "EMPTY_APPROVER_TO_ADMIN",
                            "system", "系统", defaultAdminUserId, "空审批人策略转管理员", null, null);
                }
            }
            if (!acted) {
                break;
            }
        }
        if (!gateway.isRunning(processInstanceId)) {
            Map<String, Object> instance = instances.requireInstance(tenantId, instanceId);
            if ("RUNNING".equals(instance.get("status"))) {
                instances.finalizeInstance(tenantId, instanceId, "APPROVED", finishAction,
                        finishReason, "system", "系统");
            }
        }
        return String.valueOf(instances.requireInstance(tenantId, instanceId).get("status"));
    }

    private boolean hasPendingAdhoc(long tenantId, String taskId) {
        Long count = store.jdbc().queryForObject(
                "SELECT COUNT(*) FROM erp_approval_adhoc_sign WHERE tenant_id = ? AND engine_task_id = ? AND status = 'PENDING'",
                Long.class, tenantId, taskId);
        return count != null && count > 0;
    }

    /** 读取流程定义中用户任务的审批扩展属性（自动审批、空审批人、超时配置）。 */
    public Map<String, Map<String, String>> nodeExtensions(long tenantId, long instanceId) {
        Map<String, Map<String, String>> result = new LinkedHashMap<>();
        List<String> xml = store.jdbc().query(
                "SELECT d.bpmn_xml FROM erp_approval_definition d JOIN erp_approval_instance i ON i.definition_id = d.id "
                        + "WHERE i.id = ? AND i.tenant_id = ? AND d.tenant_id = ?",
                (rs, rowNum) -> rs.getString(1), instanceId, tenantId, tenantId);
        if (xml.isEmpty() || xml.get(0) == null || xml.get(0).isBlank()) {
            return result;
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            Document document = factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.get(0).getBytes(StandardCharsets.UTF_8)));
            NodeList nodes = document.getElementsByTagNameNS("*", "userTask");
            for (int i = 0; i < nodes.getLength(); i++) {
                Element task = (Element) nodes.item(i);
                String id = task.getAttribute("id");
                if (id == null || id.isBlank()) {
                    continue;
                }
                Map<String, String> attrs = new LinkedHashMap<>();
                NamedNodeMap attributes = task.getAttributes();
                for (int a = 0; a < attributes.getLength(); a++) {
                    Node attribute = attributes.item(a);
                    String local = attribute.getLocalName() == null ? attribute.getNodeName() : attribute.getLocalName();
                    if ("autoApproveCondition".equals(local) || "emptyApproverPolicy".equals(local)
                            || "timeoutDuration".equals(local) || "timeoutAction".equals(local)
                            || "timeoutMaxRemind".equals(local) || "ccUsers".equals(local)
                            || "ccGroups".equals(local)) {
                        attrs.put(local, attribute.getNodeValue());
                    }
                }
                if (!attrs.isEmpty()) {
                    result.put(id, attrs);
                }
            }
        } catch (Exception ex) {
            // 校验阶段已保证 XML 合法；读取失败时不自动流转，交由人工处理。
            return Map.of();
        }
        return result;
    }

    private boolean evaluate(String condition, Map<String, Object> variables) {
        String expression = condition == null ? "" : condition.trim();
        if (expression.startsWith("${") && expression.endsWith("}")) {
            expression = expression.substring(2, expression.length() - 1).trim();
        }
        try {
            return truth(new ExpressionParser(expression, variables).parse());
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private static boolean truth(Object value) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof BigDecimal number) {
            return number.signum() != 0;
        }
        if (value instanceof Number number) {
            return number.doubleValue() != 0;
        }
        if (value instanceof String string) {
            return !string.isEmpty() && !"false".equalsIgnoreCase(string);
        }
        return value != null;
    }

    /** 仅支持白名单中的标识符、字面量、算术与比较/逻辑运算。 */
    private static final class ExpressionParser {
        private final String source;
        private final Map<String, Object> variables;
        private int index;

        private ExpressionParser(String source, Map<String, Object> variables) {
            this.source = source;
            this.variables = variables == null ? Map.of() : variables;
        }

        private Object parse() {
            Object value = parseOr();
            skipWhitespace();
            if (index != source.length()) {
                throw new IllegalArgumentException("unexpected token");
            }
            return value;
        }

        private Object parseOr() {
            Object left = parseAnd();
            while (match("||")) {
                Object right = parseAnd();
                left = truth(left) || truth(right);
            }
            return left;
        }

        private Object parseAnd() {
            Object left = parseEquality();
            while (match("&&")) {
                Object right = parseEquality();
                left = truth(left) && truth(right);
            }
            return left;
        }

        private Object parseEquality() {
            Object left = parseComparison();
            while (true) {
                if (match("==")) {
                    left = equal(left, parseComparison());
                } else if (match("!=")) {
                    left = !equal(left, parseComparison());
                } else {
                    return left;
                }
            }
        }

        private Object parseComparison() {
            Object left = parseAdditive();
            while (true) {
                if (match(">=")) {
                    left = compare(left, parseAdditive()) >= 0;
                } else if (match("<=")) {
                    left = compare(left, parseAdditive()) <= 0;
                } else if (match(">")) {
                    left = compare(left, parseAdditive()) > 0;
                } else if (match("<")) {
                    left = compare(left, parseAdditive()) < 0;
                } else {
                    return left;
                }
            }
        }

        private Object parseAdditive() {
            Object left = parseMultiplicative();
            while (true) {
                if (match("+")) {
                    left = add(left, parseMultiplicative());
                } else if (match("-")) {
                    left = number(left).subtract(number(parseMultiplicative()));
                } else {
                    return left;
                }
            }
        }

        private Object parseMultiplicative() {
            Object left = parseUnary();
            while (true) {
                if (match("*")) {
                    left = number(left).multiply(number(parseUnary()));
                } else if (match("/")) {
                    left = number(left).divide(number(parseUnary()), MathContext.DECIMAL128);
                } else {
                    return left;
                }
            }
        }

        private Object parseUnary() {
            if (match("!")) {
                return !truth(parseUnary());
            }
            if (match("-")) {
                return number(parseUnary()).negate();
            }
            return parsePrimary();
        }

        private Object parsePrimary() {
            skipWhitespace();
            if (index >= source.length()) {
                throw new IllegalArgumentException("unexpected end");
            }
            char ch = source.charAt(index);
            if (ch == '(') {
                index++;
                Object value = parseOr();
                if (!match(")")) {
                    throw new IllegalArgumentException("missing parenthesis");
                }
                return value;
            }
            if (ch == '\'' || ch == '"') {
                return readString(ch);
            }
            if (Character.isDigit(ch) || (ch == '.' && index + 1 < source.length()
                    && Character.isDigit(source.charAt(index + 1)))) {
                return readNumber();
            }
            if (Character.isLetter(ch) || ch == '_') {
                return readIdentifier();
            }
            throw new IllegalArgumentException("unexpected character");
        }

        private Object readIdentifier() {
            int start = index;
            while (index < source.length()
                    && (Character.isLetterOrDigit(source.charAt(index)) || source.charAt(index) == '_')) {
                index++;
            }
            String name = source.substring(start, index);
            if ("true".equals(name)) {
                return Boolean.TRUE;
            }
            if ("false".equals(name)) {
                return Boolean.FALSE;
            }
            if ("null".equals(name)) {
                return null;
            }
            return variables.get(name);
        }

        private Object readNumber() {
            int start = index;
            while (index < source.length() && (Character.isDigit(source.charAt(index)) || source.charAt(index) == '.')) {
                index++;
            }
            return new BigDecimal(source.substring(start, index));
        }

        private Object readString(char quote) {
            index++;
            StringBuilder builder = new StringBuilder();
            while (index < source.length()) {
                char ch = source.charAt(index++);
                if (ch == quote) {
                    return builder.toString();
                }
                if (ch == '\\' && index < source.length()) {
                    char escaped = source.charAt(index++);
                    builder.append(escaped == 'n' ? '\n' : escaped == 't' ? '\t' : escaped);
                } else {
                    builder.append(ch);
                }
            }
            throw new IllegalArgumentException("unterminated string");
        }

        private boolean match(String token) {
            skipWhitespace();
            if (source.startsWith(token, index)) {
                index += token.length();
                return true;
            }
            return false;
        }

        private void skipWhitespace() {
            while (index < source.length() && Character.isWhitespace(source.charAt(index))) {
                index++;
            }
        }

        private static boolean equal(Object left, Object right) {
            if (left == null || right == null) {
                return left == right;
            }
            if (isNumeric(left) && isNumeric(right)) {
                return number(left).compareTo(number(right)) == 0;
            }
            if (left instanceof Boolean || right instanceof Boolean) {
                return truth(left) == truth(right);
            }
            return String.valueOf(left).equals(String.valueOf(right));
        }

        private static int compare(Object left, Object right) {
            if (isNumeric(left) && isNumeric(right)) {
                return number(left).compareTo(number(right));
            }
            if (left instanceof Boolean || right instanceof Boolean) {
                return Boolean.compare(truth(left), truth(right));
            }
            return String.valueOf(left).compareTo(String.valueOf(right));
        }

        private static Object add(Object left, Object right) {
            if (isNumeric(left) && isNumeric(right)) {
                return number(left).add(number(right));
            }
            return String.valueOf(left) + right;
        }

        private static boolean isNumeric(Object value) {
            return value instanceof Number;
        }

        private static BigDecimal number(Object value) {
            if (value instanceof BigDecimal number) {
                return number;
            }
            if (value instanceof Number number) {
                return new BigDecimal(number.toString());
            }
            if (value == null) {
                return BigDecimal.ZERO;
            }
            try {
                return new BigDecimal(String.valueOf(value));
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("not a number");
            }
        }
    }
}
