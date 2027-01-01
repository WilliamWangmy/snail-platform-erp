package com.snail.erp.approval.application;

import com.snail.erp.approval.infrastructure.flowable.ApprovalEngineGateway;
import com.snail.erp.approval.infrastructure.flowable.ApprovalBpmnDeployTransformer;
import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalModelRepository;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.util.JsonUtils;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/** 审批模型管理：草稿、校验、发布、导入导出与简易配置。 */
@Service
public class ApprovalModelService {

    private static final Pattern KEY = Pattern.compile("[A-Za-z][A-Za-z0-9_-]{1,63}");

    private final ApprovalJdbc store;
    private final ApprovalModelRepository repository;
    private final ApprovalBpmnValidator validator;
    private final ApprovalEngineGateway gateway;
    private final ApprovalBpmnDeployTransformer deployTransformer;

    public ApprovalModelService(ApprovalJdbc store, ApprovalModelRepository repository, ApprovalBpmnValidator validator,
                                ApprovalEngineGateway gateway, ApprovalBpmnDeployTransformer deployTransformer) {
        this.store = store;
        this.repository = repository;
        this.validator = validator;
        this.gateway = gateway;
        this.deployTransformer = deployTransformer;
    }

    /** 分页查询模型。 */
    public Map<String, Object> list(int page, int size, String keyword, String status) {
        store.requirePermission("approval:model:list");
        long tenantId = store.tenantId();
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), 100);
        Long total = repository.countModels(tenantId, keyword, status);
        List<Map<String, Object>> items = repository.listModels(tenantId, keyword, status, pageSize,
                (long) (pageNo - 1) * pageSize);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("total", total == null ? 0 : total);
        result.put("page", pageNo);
        result.put("size", pageSize);
        return result;
    }

    /** 模型详情（含草稿）。 */
    public Map<String, Object> detail(long id) {
        store.requirePermission("approval:model:read");
        Map<String, Object> row = repository.findModelDetail(store.tenantId(), id);
        if (row == null) {
            throw BizException.notFound("approval.error.model_not_found");
        }
        return row;
    }

    /** 新建模型草稿。 */
    public Map<String, Object> create(Map<String, Object> input) {
        store.requirePermission("approval:model:create");
        long tenantId = store.tenantId();
        String modelKey = text(input.get("modelKey"));
        String name = text(input.get("name"));
        if (modelKey == null || !KEY.matcher(modelKey).matches()) {
            throw BizException.badRequest("approval.error.model_key");
        }
        if (name == null || name.length() > 256) {
            throw BizException.badRequest("approval.error.model_name");
        }
        String xml = optionalText(input.get("draftBpmnXml"));
        String formSchema = optionalText(input.get("draftFormSchemaJson"));
        String category = optionalText(input.get("category"));
        String templateKey = optionalText(input.get("templateKey"));
        if (templateKey != null) {
            Map<String, Object> template = repository.findActiveTemplate(tenantId, templateKey);
            if (template == null) {
                throw BizException.notFound("approval.error.template_not_found");
            }
            if (xml == null) {
                xml = optionalText(template.get("bpmnXml"));
            }
            if (formSchema == null) {
                formSchema = optionalText(template.get("formSchemaJson"));
            }
            if (category == null) {
                category = optionalText(template.get("category"));
            }
        }
        if (xml != null) {
            validator.validate(xml);
        }
        Long exists = repository.countByModelKey(tenantId, modelKey);
        if (exists != null && exists > 0) {
            throw BizException.conflict("approval.error.model_key_exists");
        }
        long id = ApprovalIds.next();
        LocalDateTime now = LocalDateTime.now();
        repository.insertModel(id, tenantId, modelKey, name, category, optionalText(input.get("description")),
                xml == null ? defaultDraftXml(modelKey, name) : xml, formSchema,
                store.numericUserId(), now);
        return detail(id);
    }

    /** 保存草稿，使用 versionLock 做乐观锁。 */
    public Map<String, Object> update(long id, Map<String, Object> input) {
        store.requirePermission("approval:model:update");
        long tenantId = store.tenantId();
        Map<String, Object> current = requireModel(id, tenantId);
        if (input.get("versionLock") != null && number(input.get("versionLock")) != number(current.get("versionLock"))) {
            throw BizException.conflict("approval.error.version_conflict");
        }
        String xml = optionalText(input.get("draftBpmnXml"));
        if (xml != null) {
            validator.validate(xml);
        }
        int updated = repository.updateDraft(id, tenantId,
                optionalText(input.get("name")), optionalText(input.get("category")), optionalText(input.get("description")),
                xml, optionalText(input.get("draftFormSchemaJson")), store.numericUserId(), LocalDateTime.now(),
                number(current.get("versionLock")));
        if (updated == 0) {
            throw BizException.conflict("approval.error.version_conflict");
        }
        return detail(id);
    }

    /** 校验模型草稿或指定 XML。 */
    public Map<String, Object> validate(long id, Map<String, Object> input) {
        store.requirePermission("approval:model:read");
        String xml;
        if (input != null && input.containsKey("bpmnXml")) {
            // 显式传入 bpmnXml 时即使为空串也按入参校验，不回退到已存草稿。
            Object raw = input.get("bpmnXml");
            xml = raw == null ? null : String.valueOf(raw);
        } else if (id > 0) {
            Map<String, Object> model = requireModel(id, store.tenantId());
            xml = (String) model.get("draftBpmnXml");
        } else {
            xml = null;
        }
        String validXml = validator.validate(xml);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("valid", true);
        result.put("variables", validator.referencedVariables(validXml));
        return result;
    }

    /** 发布不可变版本并部署到 Flowable。 */
    public Map<String, Object> publish(long id, Map<String, Object> input) {
        store.requirePermission("approval:model:publish");
        long tenantId = store.tenantId();
        Map<String, Object> model = requireModel(id, tenantId);
        String xml = optionalText(input == null ? null : input.get("bpmnXml"));
        if (xml == null) {
            xml = (String) model.get("draftBpmnXml");
        }
        String validXml = validator.validate(xml);
        String deployXml = deployTransformer.transform(validXml);
        String formSchema = input != null && input.get("formSchemaJson") != null
                ? String.valueOf(input.get("formSchemaJson")) : (String) model.get("draftFormSchemaJson");
        final String publishXml = validXml;
        return store.inTx(() -> {
            Integer maxVersion = repository.selectMaxDefinitionVersion(tenantId, id);
            int version = (maxVersion == null ? 0 : maxVersion) + 1;
            long definitionId = ApprovalIds.next();
            String modelKey = (String) model.get("modelKey");
            String name = (String) model.get("name");
            Map<String, String> deployed = gateway.deploy(tenantId, modelKey, name, deployXml);
            LocalDateTime now = LocalDateTime.now();
            repository.insertDefinition(definitionId, tenantId, id, modelKey, deployed.get("processDefinitionId"),
                    deployed.get("deploymentId"), version, publishXml, formSchema, checksum(publishXml),
                    store.numericUserId(), now);
            repository.updatePublished(id, tenantId, definitionId, publishXml, formSchema, store.numericUserId(), now);
            writeAdminLog(tenantId, "MODEL_PUBLISH", "MODEL", String.valueOf(id),
                    Map.of("definitionId", String.valueOf(definitionId), "version", version), null);
            return versionMap("definitionId", definitionId, "version", version, "processDefinitionId", deployed.get("processDefinitionId"));
        });
    }

    /** 复制模型为新草稿。 */
    public Map<String, Object> newVersion(long id, Map<String, Object> input) {
        store.requirePermission("approval:model:create");
        Map<String, Object> model = requireModel(id, store.tenantId());
        String key = input == null ? null : text(input.get("modelKey"));
        if (key == null) {
            key = model.get("modelKey") + "_" + System.currentTimeMillis();
        }
        Map<String, Object> create = new LinkedHashMap<>();
        create.put("modelKey", key);
        create.put("name", input != null && text(input.get("name")) != null ? text(input.get("name")) : model.get("name") + "（新版本）");
        create.put("category", model.get("category"));
        create.put("description", model.get("description"));
        create.put("draftBpmnXml", model.get("draftBpmnXml"));
        create.put("draftFormSchemaJson", model.get("draftFormSchemaJson"));
        return create(create);
    }

    /** 停用/启用模型，并同步已发布定义状态，确保显式 definitionId 发起同样受限。 */
    public Map<String, Object> disable(long id, boolean disabled) {
        store.requirePermission("approval:model:update");
        long tenantId = store.tenantId();
        requireModel(id, tenantId);
        return store.inTx(() -> {
            repository.updateStatus(id, tenantId, disabled ? "DISABLED" : "ACTIVE", store.numericUserId(),
                    LocalDateTime.now());
            repository.updateDefinitionStatusByModel(tenantId, id,
                    disabled ? "ACTIVE" : "DISABLED", disabled ? "DISABLED" : "ACTIVE");
            return detail(id);
        });
    }

    /** 逻辑删除模型草稿或已发布模型（D-01 契约：deleted=1，详情/列表/版本不再可见）。 */
    public Map<String, Object> delete(long id) {
        store.requirePermission("approval:model:delete");
        long tenantId = store.tenantId();
        requireModel(id, tenantId);
        return store.inTx(() -> {
            int updated = repository.softDelete(id, tenantId, store.numericUserId(), LocalDateTime.now());
            if (updated == 0) {
                throw BizException.notFound("approval.error.model_not_found");
            }
            repository.updateDefinitionStatusByModel(tenantId, id, "ACTIVE", "DISABLED");
            writeAdminLog(tenantId, "MODEL_DELETE", "MODEL", String.valueOf(id), Map.of("id", id), null);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("id", id);
            result.put("deleted", true);
            return result;
        });
    }

    /** 查询已发布版本。 */
    public List<Map<String, Object>> versions(long id) {
        store.requirePermission("approval:model:read");
        long tenantId = store.tenantId();
        requireModel(id, tenantId);
        return repository.listVersions(tenantId, id);
    }

    /** 导入模型（草稿）。 */
    public Map<String, Object> importModel(Map<String, Object> input) {
        store.requirePermission("approval:model:import");
        String xml = optionalText(input.get("bpmnXml"));
        if (xml != null) {
            validator.validate(xml);
        }
        Map<String, Object> create = new LinkedHashMap<>();
        create.put("modelKey", input.get("modelKey"));
        create.put("name", input.get("name"));
        create.put("category", input.get("category"));
        create.put("description", input.get("description"));
        create.put("draftBpmnXml", xml);
        create.put("draftFormSchemaJson", input.get("formSchemaJson"));
        return create(create);
    }

    /** 导出模型最新草稿。 */
    public Map<String, Object> exportModel(long id) {
        store.requirePermission("approval:model:export");
        Map<String, Object> model = detail(id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("modelKey", model.get("modelKey"));
        result.put("name", model.get("name"));
        result.put("category", model.get("category"));
        result.put("description", model.get("description"));
        result.put("bpmnXml", model.get("draftBpmnXml"));
        result.put("formSchemaJson", model.get("draftFormSchemaJson"));
        result.put("exportedAt", LocalDateTime.now().toString());
        return result;
    }

    /** 读取简易配置（线性审批节点）。 */
    public Map<String, Object> simpleConfig(long id) {
        Map<String, Object> model = detail(id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("modelId", id);
        result.put("modelKey", model.get("modelKey"));
        result.put("name", model.get("name"));
        result.put("bpmnXml", model.get("draftBpmnXml"));
        return result;
    }

    /** 由简易节点列表生成线性 BPMN 草稿。 */
    public Map<String, Object> saveSimpleConfig(long id, Map<String, Object> input) {
        store.requirePermission("approval:model:update");
        Map<String, Object> model = requireModel(id, store.tenantId());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = input == null || !(input.get("nodes") instanceof List<?>)
                ? List.of() : (List<Map<String, Object>>) input.get("nodes");
        if (nodes.isEmpty()) {
            throw BizException.badRequest("approval.error.simple_nodes");
        }
        String xml = simpleXml(String.valueOf(model.get("modelKey")), String.valueOf(model.get("name")), nodes);
        validator.validate(xml);
        Map<String, Object> update = new LinkedHashMap<>();
        update.put("draftBpmnXml", xml);
        update.put("versionLock", model.get("versionLock"));
        return update(id, update);
    }

    /** 无状态生成简易配置草稿，供新建模型时预览与校验。 */
    public Map<String, Object> generateSimpleConfig(Map<String, Object> input) {
        store.requirePermission("approval:model:create");
        String modelKey = optionalText(input == null ? null : input.get("modelKey"));
        if (modelKey == null) {
            modelKey = "simple_" + ApprovalIds.next();
        }
        if (!KEY.matcher(modelKey).matches()) {
            throw BizException.badRequest("approval.error.model_key");
        }
        String name = optionalText(input == null ? null : input.get("name"));
        if (name == null) {
            name = "简易审批流程";
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = input == null || !(input.get("nodes") instanceof List<?>)
                ? List.of() : (List<Map<String, Object>>) input.get("nodes");
        if (nodes.isEmpty()) {
            throw BizException.badRequest("approval.error.simple_nodes");
        }
        String xml = validator.validate(simpleXml(modelKey, name, nodes));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("modelKey", modelKey);
        result.put("name", name);
        result.put("bpmnXml", xml);
        result.put("variables", validator.referencedVariables(xml));
        return result;
    }

    /** 模拟运行：解析变量引用并返回缺失变量。 */
    public Map<String, Object> simulate(long id, Map<String, Object> input) {
        store.requirePermission("approval:model:read");
        String xml = input != null && input.get("bpmnXml") != null
                ? String.valueOf(input.get("bpmnXml")) : (String) requireModel(id, store.tenantId()).get("draftBpmnXml");
        String valid = validator.validate(xml);
        List<String> required = validator.referencedVariables(valid);
        @SuppressWarnings("unchecked")
        Map<String, Object> variables = input != null && input.get("variables") instanceof Map<?, ?> map
                ? (Map<String, Object>) map : Map.of();
        List<String> missing = required.stream().filter(name -> !variables.containsKey(name)).toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("valid", true);
        result.put("requiredVariables", required);
        result.put("missingVariables", missing);
        result.put("simulated", missing.isEmpty());
        return result;
    }

    private Map<String, Object> requireModel(long id, long tenantId) {
        Map<String, Object> row = repository.findModelDetail(tenantId, id);
        if (row == null) {
            throw BizException.notFound("approval.error.model_not_found");
        }
        return row;
    }

    private void writeAdminLog(long tenantId, String action, String targetType, String targetId, Object detail, String reason) {
        repository.insertAdminLog(ApprovalIds.next(), tenantId, store.userId(), action, targetType, targetId,
                JsonUtils.toJson(detail), reason, LocalDateTime.now());
    }

    private static Map<String, Object> versionMap(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            map.put(String.valueOf(pairs[i]), pairs[i + 1]);
        }
        return map;
    }

    private static String defaultDraftXml(String modelKey, String name) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" "
                + "xmlns:flowable=\"http://flowable.org/bpmn\" targetNamespace=\"http://snail.com/approval\">"
                + "<process id=\"" + modelKey + "\" name=\"" + escape(name) + "\" isExecutable=\"true\">"
                + "<startEvent id=\"start\"/><userTask id=\"approve\" name=\"审批\" flowable:assignee=\"${initiator}\"/>"
                + "<endEvent id=\"end\"/><sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"approve\"/>"
                + "<sequenceFlow id=\"f2\" sourceRef=\"approve\" targetRef=\"end\"/></process></definitions>";
    }

    private static String simpleXml(String modelKey, String name, List<Map<String, Object>> nodes) {
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>").
                append("<definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" xmlns:flowable=\"http://flowable.org/bpmn\" targetNamespace=\"http://snail.com/approval\">").
                append("<process id=\"").append(modelKey).append("\" name=\"").append(escape(name)).append("\" isExecutable=\"true\">").
                append("<startEvent id=\"start\"/>");
        StringBuilder flows = new StringBuilder();
        String previous = "start";
        for (int i = 0; i < nodes.size(); i++) {
            Map<String, Object> node = nodes.get(i);
            String nodeId = "approve_" + (i + 1);
            String nodeName = node.get("name") == null ? "审批" + (i + 1) : String.valueOf(node.get("name"));
            xml.append("<userTask id=\"").append(nodeId).append("\" name=\"").append(escape(nodeName)).append("\"");
            String assignee = optionalText(node.get("assignee"));
            String candidateUsers = optionalText(node.get("candidateUsers"));
            String candidateGroups = optionalText(node.get("candidateGroups"));
            if (assignee != null) {
                xml.append(" flowable:assignee=\"").append(escape(assignee)).append("\"");
            }
            if (candidateUsers != null) {
                xml.append(" flowable:candidateUsers=\"").append(escape(candidateUsers)).append("\"");
            }
            if (candidateGroups != null) {
                xml.append(" flowable:candidateGroups=\"").append(escape(candidateGroups)).append("\"");
            }
            xml.append("/>");
            flows.append("<sequenceFlow id=\"flow_").append(i).append("\" sourceRef=\"").append(previous)
                    .append("\" targetRef=\"").append(nodeId).append("\"/>");
            previous = nodeId;
        }
        xml.append("<endEvent id=\"end\"/>").append(flows)
                .append("<sequenceFlow id=\"flow_end\" sourceRef=\"").append(previous).append("\" targetRef=\"end\"/>")
                .append("</process></definitions>");
        return xml.toString();
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String checksum(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String text(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }

    private static String optionalText(Object value) {
        return text(value);
    }

    private static long number(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (Exception ex) {
            return -1;
        }
    }
}
