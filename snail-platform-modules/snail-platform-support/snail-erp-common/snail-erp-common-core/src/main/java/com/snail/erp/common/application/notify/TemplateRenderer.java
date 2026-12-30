package com.snail.erp.common.application.notify;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.config.CommonProperties;
import com.snail.platform.framework.core.error.BizException;
import freemarker.core.TemplateClassResolver;
import freemarker.template.Configuration;
import freemarker.template.DefaultObjectWrapperBuilder;
import freemarker.template.Template;
import freemarker.template.TemplateExceptionHandler;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 通知模板渲染器：FreeMarker 严格模式 + 变量白名单 + 风险语法拦截 + 输出长度限制。
 *
 * <p>模板正文按纯文本处理（从 StringReader 直接编译，不走模板加载器），
 * 禁止 include/import/assign/macro 等指令与 ?new/?api/?eval/?interpret 等内建函数，
 * 防止任意类访问与模板注入。所有失败统一抛 {@code COMMON_NOTIFY_VARIABLE_INVALID}。</p>
 */
@Component
public class TemplateRenderer {

    /** 主题最大长度。 */
    public static final int MAX_SUBJECT_LENGTH = 200;
    /** 变量名格式。 */
    private static final Pattern VAR_NAME = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]{0,63}$");
    /** 单个变量值的最大字符数。 */
    private static final int MAX_VARIABLE_VALUE_LENGTH = 4096;

    /**
     * 风险指令：禁用 include/import/assign/macro/function/global/setting/nested/compress 等可改写命名空间或环境的指令。
     * 允许 if/else/elseif/list/items/sep/break/continue/rt/lt/nt/t 等纯控制流。
     */
    private static final Pattern FORBIDDEN_DIRECTIVE = Pattern.compile(
            "<#\\s*/?\\s*(include|import|assign|macro|function|global|setting|nested|compress|escape|noescape|"
                    + "outputformat|stop|return|attempt|recover)\\b", Pattern.CASE_INSENSITIVE);
    /** 风险内建函数：禁止类解析、任意对象 API、动态求值与包装器暴露。 */
    private static final Pattern FORBIDDEN_BUILTIN = Pattern.compile(
            "\\?\\s*(new|api|eval|interpret|object_wrapper|with_args|to_json|is_transform)\\b",
            Pattern.CASE_INSENSITIVE);
    /** 风险特殊变量：禁止访问数据模型、全局变量、命名空间、环境与运行时对象。 */
    private static final Pattern FORBIDDEN_SPECIAL_VAR = Pattern.compile(
            "(?<![A-Za-z0-9_])\\.\\s*(data_model|globals|vars|namespace|main|now|locale|lang|environment|version|"
                    + "output_encoding|url_escaping_charset|pass)\\b", Pattern.CASE_INSENSITIVE);
    /** 风险方法调用：禁止 Java 方法调用风格（obj.method(...)），内建函数如 ?string(...) 不受影响。 */
    private static final Pattern FORBIDDEN_METHOD_CALL = Pattern.compile(
            "(?:\\b[A-Za-z_][A-Za-z0-9_]*|\\)|\\])\\s*\\.\\s*[A-Za-z_][A-Za-z0-9_]*\\s*\\(");

    /** FreeMarker 严格配置（线程安全，初始化一次）。 */
    private final Configuration configuration;
    /** 配置属性。 */
    private final CommonProperties properties;
    /** JSON 解析器。 */
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 创建渲染器。
     *
     * @param properties 配置属性
     */
    public TemplateRenderer(CommonProperties properties) {
        this.properties = properties;
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_34);
        cfg.setDefaultEncoding(StandardCharsets.UTF_8.name());
        cfg.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        cfg.setObjectWrapper(new DefaultObjectWrapperBuilder(Configuration.VERSION_2_3_34).build());
        // 禁止 ?new 解析任意类，禁止 ?api 暴露底层对象 API
        cfg.setNewBuiltinClassResolver(TemplateClassResolver.ALLOWS_NOTHING_RESOLVER);
        cfg.setAPIBuiltinEnabled(false);
        cfg.setLogTemplateExceptions(false);
        cfg.setWrapUncheckedExceptions(true);
        cfg.setLocale(Locale.ROOT);
        this.configuration = cfg;
    }

    /**
     * 渲染结果：主题与正文均为纯文本。
     *
     * @param subject 渲染后主题
     * @param content 渲染后正文
     */
    public record RenderedTemplate(String subject, String content) {
    }

    /**
     * 校验变量 schema JSON 合法性并返回声明的变量名集合；空 schema 返回空集合（表示不限制）。
     *
     * @param variableSchema JSON 字符串，可为空
     * @return 变量名白名单（保持顺序）
     * @throws BizException 非法 JSON 或非法变量名
     */
    public Set<String> validateSchema(String variableSchema) {
        if (variableSchema == null || variableSchema.isBlank()) {
            return new LinkedHashSet<>();
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(variableSchema);
        } catch (IOException ex) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, "variableSchema");
        }
        if (root == null || root.isNull()) {
            return new LinkedHashSet<>();
        }
        Set<String> names = new LinkedHashSet<>();
        if (root.isObject()) {
            // 兼容 {"properties":{...}} 的 JSON Schema 形态
            JsonNode props = root.get("properties");
            if (props != null && props.isObject()) {
                collectObjectKeys(props, names);
            } else {
                collectObjectKeys(root, names);
            }
        } else if (root.isArray()) {
            for (JsonNode node : root) {
                if (node.isTextual()) {
                    addName(names, node.asText());
                } else if (node.isObject() && node.hasNonNull("name") && node.get("name").isTextual()) {
                    addName(names, node.get("name").asText());
                } else {
                    throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, "variableSchema");
                }
            }
        } else {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, "variableSchema");
        }
        return names;
    }

    /**
     * 收集 JSON 对象键作为变量名。
     *
     * @param object JSON 对象节点
     * @param names 收集结果
     */
    private void collectObjectKeys(JsonNode object, Set<String> names) {
        Iterator<String> fieldNames = object.fieldNames();
        while (fieldNames.hasNext()) {
            addName(names, fieldNames.next());
        }
    }

    /**
     * 校验并加入变量名。
     *
     * @param names 收集结果
     * @param name 变量名
     */
    private void addName(Set<String> names, String name) {
        if (name == null || !VAR_NAME.matcher(name).matches()) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, "variableSchema");
        }
        names.add(name);
    }

    /**
     * 校验模板源码：拒绝风险语法，并做一次语法编译检查（不渲染）。
     *
     * @param source 模板源码
     * @param field 字段名（subject/content，仅用于诊断，不进入对外错误信息）
     */
    public void validateSource(String source, String field) {
        if (source == null) {
            return;
        }
        rejectDangerous(source, field);
        // 语法编译检查：解析失败说明模板语法非法
        try {
            new Template("validate-" + field, new StringReader(source), configuration);
        } catch (IOException | RuntimeException ex) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, field);
        }
    }

    /**
     * 渲染主题与正文：严格校验变量白名单、值类型，输出超长或渲染失败统一抛变量错误。
     *
     * @param subjectTemplate 主题模板
     * @param contentTemplate 正文模板
     * @param variableSchema 变量 schema（可为空）
     * @param variables 变量值（仅允许简单类型）
     * @return 渲染后的纯文本主题与正文
     * @throws BizException COMMON_NOTIFY_VARIABLE_INVALID
     */
    public RenderedTemplate render(String subjectTemplate, String contentTemplate, String variableSchema,
                                   Map<String, Object> variables) {
        if (subjectTemplate == null || contentTemplate == null) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, "template");
        }
        Set<String> declared = validateSchema(variableSchema);
        Map<String, Object> model = buildModel(declared, variables);
        String subject = renderOne("subject", subjectTemplate, model, MAX_SUBJECT_LENGTH);
        String content = renderOne("content", contentTemplate, model,
                Math.max(1, properties.getNotify().getMaxMessageContentLength()));
        if (subject.isBlank() || content.isBlank()) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, "output");
        }
        return new RenderedTemplate(subject, content);
    }

    /**
     * 按白名单构建数据模型：schema 非空时仅接受声明变量，空 schema 时接受全部合法简单变量。
     *
     * @param declared 声明的变量名
     * @param variables 传入变量
     * @return 可用于 FreeMarker 的数据模型（仅简单值）
     */
    private Map<String, Object> buildModel(Set<String> declared, Map<String, Object> variables) {
        Map<String, Object> source = variables == null ? Map.of() : variables;
        Set<String> allowed = declared.isEmpty() ? source.keySet() : declared;
        // 声明了白名单但传入了未声明变量：视为非法变量（不静默丢弃，避免调用方误用）
        for (String key : source.keySet()) {
            if (key == null || !VAR_NAME.matcher(key).matches()) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, "variableName");
            }
            if (!declared.isEmpty() && !declared.contains(key)) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, key);
            }
        }
        Map<String, Object> model = new HashMap<>();
        // 声明变量全部视为必填：缺失或空串均拒绝
        for (String name : allowed) {
            Object value = source.get(name);
            Object simple = normalizeValue(name, value);
            if (simple instanceof String str && str.isBlank()) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, name);
            }
            model.put(name, simple);
        }
        return model;
    }

    /**
     * 变量值类型与长度校验：仅允许 String/Number/Boolean/Character/日期时间等简单类型，拒绝集合、Map 与任意对象。
     *
     * @param name 变量名
     * @param value 原始值
     * @return 渲染用值
     */
    private Object normalizeValue(String name, Object value) {
        if (value == null) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, name);
        }
        if (value instanceof String str) {
            if (str.length() > MAX_VARIABLE_VALUE_LENGTH) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, name);
            }
            return str;
        }
        if (value instanceof Boolean || value instanceof Integer || value instanceof Long
                || value instanceof Short || value instanceof Byte || value instanceof java.math.BigDecimal
                || value instanceof java.math.BigInteger || value instanceof Double || value instanceof Float) {
            if (value instanceof Double d && (d.isNaN() || d.isInfinite())) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, name);
            }
            if (value instanceof Float f && (f.isNaN() || f.isInfinite())) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, name);
            }
            return value;
        }
        if (value instanceof Character ch) {
            return String.valueOf(ch);
        }
        if (value instanceof Date date) {
            return date.toInstant();
        }
        if (value instanceof TemporalAccessor temporal) {
            if (temporal.toString().length() > MAX_VARIABLE_VALUE_LENGTH) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, name);
            }
            // java.time 类型被 DefaultObjectWrapper 视为未知类型，转为字符串避免包装器方法暴露
            return temporal.toString();
        }
        if (value instanceof Enum<?> en) {
            return en.name();
        }
        throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, name);
    }

    /**
     * 渲染单个模板并校验输出长度；任何渲染异常统一映射为变量错误。
     *
     * @param name 模板名（subject/content）
     * @param source 模板源码
     * @param model 数据模型
     * @param maxLength 输出最大字符数
     * @return 渲染结果
     */
    private String renderOne(String name, String source, Map<String, Object> model, int maxLength) {
        rejectDangerous(source, name);
        try {
            Template template = new Template(name, new StringReader(source), configuration);
            StringWriter writer = new StringWriter(256);
            template.process(model, writer);
            String output = writer.toString();
            if (output.length() > maxLength) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, name);
            }
            return output;
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, name);
        }
    }

    /**
     * 拦截风险语法：危险指令、危险内建、特殊变量与未知内建调用。
     *
     * @param source 模板源码
     * @param field 字段名
     */
    private void rejectDangerous(String source, String field) {
        if (FORBIDDEN_DIRECTIVE.matcher(source).find()
                || FORBIDDEN_BUILTIN.matcher(source).find()
                || FORBIDDEN_SPECIAL_VAR.matcher(source).find()
                || FORBIDDEN_METHOD_CALL.matcher(source).find()) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID, field);
        }
    }

    /**
     * 计算模板源码摘要（仅用于诊断，不落库）。
     *
     * @param source 源码
     * @return 十六进制摘要
     */
    static String digest(String source) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest((source == null ? "" : source).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            return "";
        }
    }
}
