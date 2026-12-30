package com.snail.erp.common.starter.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.application.notify.TemplateRenderer;
import com.snail.erp.common.config.CommonProperties;
import com.snail.platform.framework.core.error.BizException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 模板渲染器单测：严格变量白名单、简单值类型、风险语法拦截与输出长度限制。
 */
class TemplateRendererTest {

    /** 被测渲染器，使用默认通知配置。 */
    private final TemplateRenderer renderer = new TemplateRenderer(new CommonProperties());

    /** 声明 name 与 code 两个变量的 JSON Schema。 */
    private static final String SCHEMA = "{\"properties\":{\"name\":{\"type\":\"string\"},"
            + "\"code\":{\"type\":\"string\"}}}";

    /**
     * 渲染并断言错误码为变量非法。
     *
     * @param subject 主题模板
     * @param content 正文模板
     * @param schema 变量 schema
     * @param variables 变量值
     */
    private void assertVariableInvalid(String subject, String content, String schema, Map<String, Object> variables) {
        assertThatThrownBy(() -> renderer.render(subject, content, schema, variables))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID);
    }

    @Test
    void rendersDeclaredVariablesAsPlainText() {
        TemplateRenderer.RenderedTemplate rendered = renderer.render("您好 ${name}", "编号 ${code} 已生成",
                SCHEMA, Map.of("name", "张三", "code", "A-1"));
        assertThat(rendered.subject()).isEqualTo("您好 张三");
        assertThat(rendered.content()).isEqualTo("编号 A-1 已生成");
    }

    @Test
    void emptySchemaAllowsProvidedSimpleVariables() {
        TemplateRenderer.RenderedTemplate rendered = renderer.render("Hi ${name}", "N=${n}", null,
                Map.of("name", "Ann", "n", 3));
        assertThat(rendered.subject()).isEqualTo("Hi Ann");
        assertThat(rendered.content()).isEqualTo("N=3");
    }

    @Test
    void rejectsUndeclaredVariable() {
        assertVariableInvalid("您好 ${name}", "body",
                SCHEMA, Map.of("name", "张三", "code", "A-1", "other", "x"));
    }

    @Test
    void rejectsMissingOrBlankRequiredVariable() {
        assertVariableInvalid("您好 ${name}", "body", SCHEMA, Map.of("name", "张三"));
        assertVariableInvalid("您好 ${name}", "body", SCHEMA, Map.of("name", "张三", "code", "   "));
    }

    @Test
    void rejectsComplexValues() {
        Map<String, Object> variables = new HashMap<>();
        variables.put("name", "张三");
        variables.put("code", List.of("A-1"));
        assertVariableInvalid("您好 ${name}", "body", SCHEMA, variables);
        assertVariableInvalid("您好 ${name}", "body", SCHEMA, Map.of("name", Map.of("k", "v"), "code", "A-1"));
    }

    @Test
    void rejectsDangerousTemplateSyntax() {
        Map<String, Object> variables = Map.of("name", "张三", "code", "A-1");
        // assign 指令可改写命名空间
        assertVariableInvalid("<#assign x=1>${name}", "body", SCHEMA, variables);
        // ?new 动态解析任意类
        assertVariableInvalid("${name}", "${code?new()}", SCHEMA, variables);
        // ?api 暴露底层对象 API
        assertVariableInvalid("${name}", "${code?api}", SCHEMA, variables);
        // 禁止访问数据模型等特殊变量
        assertVariableInvalid("${name}", "${.data_model}", SCHEMA, variables);
        // 禁止 Java 方法调用风格
        assertVariableInvalid("${name}", "${name.toString()}", SCHEMA, variables);
    }

    @Test
    void rejectsOverlongSubjectAndInvalidSchema() {
        String longSubject = "x".repeat(TemplateRenderer.MAX_SUBJECT_LENGTH + 1);
        assertVariableInvalid(longSubject, "body", null, Map.of());
        assertThatThrownBy(() -> renderer.validateSchema("{bad"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getErrorCode())
                .isEqualTo(CommonErrorCode.COMMON_NOTIFY_VARIABLE_INVALID);
    }
}
