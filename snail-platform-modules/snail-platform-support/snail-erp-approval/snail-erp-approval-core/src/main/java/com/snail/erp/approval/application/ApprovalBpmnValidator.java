package com.snail.erp.approval.application;

import com.snail.platform.framework.core.error.BizException;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/** BPMN 2.0 安全校验器：仅接受受控审批元素与表达式。 */
@Component
public class ApprovalBpmnValidator {

    private static final int MAX_XML_BYTES = 2 * 1024 * 1024;
    private static final int MAX_ELEMENTS = 300;
    private static final Set<String> ELEMENTS = Set.of(
            "definitions", "process", "startEvent", "endEvent", "userTask", "serviceTask",
            "exclusiveGateway", "parallelGateway", "inclusiveGateway", "sequenceFlow",
            "conditionExpression", "documentation", "extensionElements", "incoming", "outgoing",
            "multiInstanceLoopCharacteristics", "completionCondition", "formalExpression",
            "boundaryEvent", "timerEventDefinition", "timeDuration", "timeCycle", "timeDate",
            // BPMN 图形交换（DI）元素：仅用于设计器还原图形布局，不参与流程执行。
            "BPMNDiagram", "BPMNPlane", "BPMNShape", "BPMNEdge", "BPMNLabel", "BPMNLabelStyle", "Bounds", "Font", "waypoint");
    private static final Set<String> CONDITION_ATTRS = Set.of("autoApproveCondition");
    private static final Set<String> EMPTY_APPROVER_POLICIES = Set.of("AUTO_APPROVE", "REJECT", "TO_ADMIN", "BLOCK");
    private static final Set<String> TIMEOUT_ACTIONS = Set.of("REMIND", "AUTO_APPROVE", "AUTO_REJECT", "ESCALATE", "TO_ADMIN");
    private static final Pattern EXPRESSION = Pattern.compile("\\$\\{([^}]*)}");
    private static final Pattern EXPRESSION_BODY = Pattern.compile(
            "[A-Za-z_][A-Za-z0-9_]*|'(?:\\\\.|[^'])*'|\"(?:\\\\.|[^\"])*\"|[0-9]+(?:\\.[0-9]+)?"
                    + "|&&|\\|\\||==|!=|>=|<=|>|<|!|\\+|-|\\*|/|\\(|\\)|[ \\t\\r\\n]+");
    private static final Pattern NUMBER_BOOLEAN = Pattern.compile("[-+*/()\\s0-9.]+|true|false");
    private static final Pattern ISO_TIMER = Pattern.compile("[PR][0-9T:+\\-/A-Za-z.]+");

    /** 校验并返回规范化 XML 文本。 */
    public String validate(String xml) {
        if (xml == null || xml.isBlank()) {
            throw BizException.badRequest("approval.error.bpmn_empty");
        }
        byte[] bytes = xml.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_XML_BYTES) {
            throw BizException.badRequest("approval.error.bpmn_size");
        }
        String lower = xml.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("<!doctype") || lower.contains("<!entity") || lower.contains("<?xml-stylesheet")) {
            throw BizException.badRequest("approval.error.bpmn_doctype");
        }
        Document document;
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
            document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
        } catch (Exception ex) {
            throw BizException.badRequest("approval.error.bpmn_xml");
        }
        Element root = document.getDocumentElement();
        NodeList all = document.getElementsByTagNameNS("*", "*");
        if (all.getLength() > MAX_ELEMENTS) {
            throw BizException.badRequest("approval.error.bpmn_elements");
        }
        List<Element> processes = new ArrayList<>();
        List<Element> starts = new ArrayList<>();
        List<Element> ends = new ArrayList<>();
        int userTasks = 0;
        Set<String> ids = new java.util.HashSet<>();
        for (int i = 0; i < all.getLength(); i++) {
            Element element = (Element) all.item(i);
            String local = element.getLocalName() == null ? element.getNodeName() : element.getLocalName();
            if (!ELEMENTS.contains(local)) {
                throw BizException.badRequest("approval.error.bpmn_element");
            }
            if ("process".equals(local)) {
                processes.add(element);
            }
            if ("startEvent".equals(local)) {
                starts.add(element);
            }
            if ("endEvent".equals(local)) {
                ends.add(element);
            }
            if ("userTask".equals(local)) {
                userTasks++;
            }
            String id = element.getAttribute("id");
            if (id != null && !id.isBlank() && !ids.add(id)) {
                throw BizException.badRequest("approval.error.bpmn_duplicate_id");
            }
            NamedNodeMap attributes = element.getAttributes();
            for (int a = 0; a < attributes.getLength(); a++) {
                Node attribute = attributes.item(a);
                String name = attribute.getNodeName();
                String localAttr = attribute.getLocalName() == null ? name : attribute.getLocalName();
                String value = attribute.getNodeValue();
                if (name.startsWith("xmlns")) {
                    continue;
                }
                if (localAttr.equals("class") || localAttr.equals("delegateExpression") || localAttr.equals("expression")) {
                    throw BizException.badRequest("approval.error.bpmn_attribute");
                }
                if (value != null && value.toLowerCase(java.util.Locale.ROOT).contains("javascript:")) {
                    throw BizException.badRequest("approval.error.bpmn_expression");
                }
                if (value != null && (value.contains("${") || value.contains("#{"))) {
                    validateExpressions(value, false);
                }
                if ("emptyApproverPolicy".equals(localAttr)
                        && !EMPTY_APPROVER_POLICIES.contains(value == null ? "" : value.trim().toUpperCase(java.util.Locale.ROOT))) {
                    throw BizException.badRequest("approval.error.bpmn_expression");
                }
                if ("timeoutAction".equals(localAttr)
                        && !TIMEOUT_ACTIONS.contains(value == null ? "" : value.trim().toUpperCase(java.util.Locale.ROOT))) {
                    throw BizException.badRequest("approval.error.bpmn_expression");
                }
                if (CONDITION_ATTRS.contains(localAttr) || localAttr.toLowerCase(java.util.Locale.ROOT).contains("condition")) {
                    validateExpressions(value, false);
                }
            }
            if ("conditionExpression".equals(local) || "completionCondition".equals(local) || "formalExpression".equals(local)) {
                validateExpressions(element.getTextContent(), false);
            }
            if ("timeDuration".equals(local) || "timeCycle".equals(local) || "timeDate".equals(local)) {
                String timerValue = element.getTextContent() == null ? "" : element.getTextContent().trim();
                if (!ISO_TIMER.matcher(timerValue).matches()) {
                    throw BizException.badRequest("approval.error.bpmn_expression");
                }
            }
            if ("serviceTask".equals(local)) {
                String handler = flowableAttr(element, "handlerKey");
                if (handler == null || handler.isBlank()) {
                    throw BizException.badRequest("approval.error.bpmn_handler");
                }
            }
        }
        if (root == null || processes.size() != 1 || starts.size() != 1 || ends.isEmpty() || userTasks == 0) {
            throw BizException.badRequest("approval.error.bpmn_structure");
        }
        return xml;
    }

    /** 提取条件表达式变量名，供下一节点预测使用。 */
    public List<String> referencedVariables(String xml) {
        List<String> names = new ArrayList<>();
        Matcher matcher = EXPRESSION.matcher(xml == null ? "" : xml);
        while (matcher.find()) {
            // BPMN 中运算符常以 XML 实体（&lt; / &gt; / &amp;）保存，须先还原再提取标识符。
            String body = matcher.group(1)
                    .replace("&lt;", "<").replace("&gt;", ">")
                    .replace("&quot;", "\"").replace("&apos;", "'")
                    .replace("&amp;", "&");
            body = body.replaceAll("'(?:\\\\.|[^'])*'|\"(?:\\\\.|[^\"])*\"", " ");
            Matcher identifier = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*").matcher(body);
            while (identifier.find()) {
                String word = identifier.group();
                if (!Set.of("true", "false", "null", "empty", "and", "or", "not", "eq", "ne", "lt", "gt",
                        "le", "ge", "div", "mod").contains(word) && !names.contains(word)) {
                    names.add(word);
                }
            }
        }
        return names;
    }

    private String flowableAttr(Element element, String localName) {
        for (int i = 0; i < element.getAttributes().getLength(); i++) {
            Node attr = element.getAttributes().item(i);
            if (localName.equals(attr.getLocalName()) || localName.equals(attr.getNodeName())) {
                return attr.getNodeValue();
            }
        }
        return null;
    }

    private void validateExpressions(String value, boolean allowEmpty) {
        if (value == null || value.isBlank()) {
            if (allowEmpty) {
                return;
            }
            throw BizException.badRequest("approval.error.bpmn_expression");
        }
        String trimmed = value.trim();
        if (NUMBER_BOOLEAN.matcher(trimmed).matches()) {
            return;
        }
        Matcher matcher = EXPRESSION.matcher(trimmed);
        int cursor = 0;
        boolean found = false;
        StringBuilder remainder = new StringBuilder();
        while (matcher.find()) {
            found = true;
            remainder.append(trimmed, cursor, matcher.start());
            String body = matcher.group(1).trim();
            if (body.isEmpty()) {
                throw BizException.badRequest("approval.error.bpmn_expression");
            }
            Matcher token = EXPRESSION_BODY.matcher(body);
            int position = 0;
            while (token.find()) {
                if (token.start() != position) {
                    throw BizException.badRequest("approval.error.bpmn_expression");
                }
                position = token.end();
            }
            if (position != body.length() || body.contains(".") || body.contains(",")
                    || body.contains("[") || body.contains("]") || body.contains("#") || body.contains("@")
                    || body.contains(";") || body.contains("=>") || body.contains("new ")) {
                throw BizException.badRequest("approval.error.bpmn_expression");
            }
            cursor = matcher.end();
        }
        remainder.append(trimmed.substring(cursor));
        String left = remainder.toString().trim();
        if (!found) {
            throw BizException.badRequest("approval.error.bpmn_expression");
        }
        if (!left.isEmpty() && !left.equals("true") && !left.equals("false") && !left.matches("[\\s()&|!]+")) {
            throw BizException.badRequest("approval.error.bpmn_expression");
        }
        if (left.contains("${") || left.contains("#{")) {
            throw BizException.badRequest("approval.error.bpmn_expression");
        }
    }
}
