package com.snail.platform.framework.web.error;

import com.snail.platform.framework.core.constant.SnailHeaders;
import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.core.error.CommonErrorCode;
import com.snail.platform.framework.core.error.ErrorCode;
import com.snail.platform.framework.core.error.SnailException;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.i18n.I18nMessageResolver;
import com.snail.platform.framework.i18n.I18nProperties;
import com.snail.platform.framework.i18n.SnailLocaleContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.MethodParameter;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingMatrixVariableException;
import org.springframework.web.bind.MissingRequestCookieException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingRequestValueException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 统一异常处理器。
 *
 * <p>将 framework-core 的 {@link SnailException}、参数校验异常与框架级异常统一映射为
 * {@link ApiResponse} 错误响应：HTTP 状态取自 {@code ErrorCode.defaultHttpStatus}，
 * message 经 framework-i18n 的 {@link I18nMessageResolver} 按当前 Locale 解析，
 * 禁止返回异常原始 message、堆栈或自行拼接文案；缺 key 时按默认消息或 messageKey 兜底。</p>
 *
 * <p>覆盖场景与 HTTP 状态映射：</p>
 * <ul>
 * <li>请求参数校验失败 → 400，稳定校验错误码，字段级明细置于 {@code data.errors[]}；</li>
 * <li>业务异常 → 按异常定义，使用业务错误码与消息 key；</li>
 * <li>资源不存在 → 404；状态冲突 → 409；上传超限 → 413；方法/媒体类型不支持 → 405/415；</li>
 * <li>未处理异常 → 500（snail.common.error.internal），日志记录 traceId 与异常堆栈。</li>
 * </ul>
 *
 * <p>错误响应头同步返回 Content-Language，与 LocaleFilter 解析结果一致；
 * 4xx 记录 WARN、5xx 记录 ERROR（含堆栈），响应不泄漏堆栈、SQL、类名或内部路径。</p>
 */
@RestControllerAdvice
public class GlobalWebExceptionHandler {

    /** 消息 key 形状：小写字母开头、点分隔（如 snail.validation.enum-value）。 */
    private static final Pattern MESSAGE_KEY_PATTERN = Pattern.compile("[a-z][a-z0-9]*(?:\\.[a-z0-9][a-z0-9-]*)+");

    /** 未解析的 {key} 消息模板形状。 */
    private static final Pattern KEY_TEMPLATE_PATTERN = Pattern.compile("^\\{(" + MESSAGE_KEY_PATTERN.pattern() + ")}$");

    private static final Logger log = LoggerFactory.getLogger(GlobalWebExceptionHandler.class);

    /** 消息解析入口。 */
    private final I18nMessageResolver messageResolver;

    /** 国际化配置，提供 default-locale 兜底。 */
    private final I18nProperties i18nProperties;

    /** 统一错误写出器，供无法协商响应内容的场景直接写出。 */
    private final SnailErrorWriter errorWriter;

    /**
     * 创建统一异常处理器。
     *
     * @param messageResolver 消息解析器
     * @param i18nProperties 国际化配置
     * @param errorWriter 统一错误写出器
     */
    public GlobalWebExceptionHandler(I18nMessageResolver messageResolver, I18nProperties i18nProperties,
                                     SnailErrorWriter errorWriter) {
        this.messageResolver = messageResolver;
        this.i18nProperties = i18nProperties;
        this.errorWriter = errorWriter;
    }

    /**
     * 业务与系统异常（framework-core 契约异常，含 {@code BizException}）。
     */
    @ExceptionHandler(SnailException.class)
    public ResponseEntity<ApiResponse<Void>> handleSnailException(SnailException ex, HttpServletRequest request) {
        logSnailException(ex, request);
        return buildResponse(ex.getErrorCode(), ex.getHttpStatus(), ex.getArgs(), null);
    }

    /**
     * 参数校验失败：@Valid 请求体与表单绑定（{@code MethodArgumentNotValidException} 为其子类）。
     */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiResponse<ValidationErrorDetails>> handleBindException(BindException ex,
                                                                                    HttpServletRequest request) {
        log.warn("参数校验失败 traceId={} method={} uri={}", TraceContext.get(),
                request.getMethod(), request.getRequestURI());
        ValidationErrorDetails details = new ValidationErrorDetails(toFieldErrorItems(ex.getBindingResult()));
        return buildResponse(CommonErrorCode.VALIDATION_ERROR, CommonErrorCode.VALIDATION_ERROR.defaultHttpStatus(),
                null, details);
    }

    /**
     * 控制器方法参数校验失败（Spring MVC 内置方法级校验，如 @RequestParam 上的约束注解）。
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<ValidationErrorDetails>> handleMethodValidation(
            HandlerMethodValidationException ex, HttpServletRequest request) {
        log.warn("参数校验失败 traceId={} method={} uri={}", TraceContext.get(),
                request.getMethod(), request.getRequestURI());
        List<FieldErrorItem> items = new ArrayList<>();
        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            MethodParameter parameter = result.getMethodParameter();
            String field = parameter.getParameterName() != null
                    ? parameter.getParameterName()
                    : parameter.toString();
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                String code = stableCode(error);
                items.add(new FieldErrorItem(field, code,
                        resolveMessage(code, error.getArguments(), error.getDefaultMessage())));
            }
        }
        for (MessageSourceResolvable error : ex.getCrossParameterValidationResults()) {
            String code = stableCode(error);
            items.add(new FieldErrorItem("", code,
                    resolveMessage(code, error.getArguments(), error.getDefaultMessage())));
        }
        return buildResponse(CommonErrorCode.VALIDATION_ERROR, CommonErrorCode.VALIDATION_ERROR.defaultHttpStatus(),
                null, new ValidationErrorDetails(items));
    }

    /**
     * @Validated 方法参数/返回值约束校验失败。
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<ValidationErrorDetails>> handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {
        log.warn("参数校验失败 traceId={} method={} uri={}", TraceContext.get(),
                request.getMethod(), request.getRequestURI());
        List<FieldErrorItem> items = new ArrayList<>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            String code = stableViolationCode(violation);
            items.add(new FieldErrorItem(violation.getPropertyPath().toString(), code,
                    resolveViolationMessage(violation, code)));
        }
        return buildResponse(CommonErrorCode.VALIDATION_ERROR, CommonErrorCode.VALIDATION_ERROR.defaultHttpStatus(),
                null, new ValidationErrorDetails(items));
    }

    /**
     * 请求参数（查询参数、请求头、Cookie、矩阵变量）缺失；缺失路径变量属于服务端配置错误，不在此列。
     */
    @ExceptionHandler({MissingServletRequestParameterException.class, MissingRequestHeaderException.class,
            MissingRequestCookieException.class, MissingMatrixVariableException.class})
    public ResponseEntity<ApiResponse<Void>> handleMissingRequestValue(MissingRequestValueException ex,
                                                                       HttpServletRequest request) {
        log.warn("请求参数缺失 traceId={} method={} uri={} detail={}", TraceContext.get(),
                request.getMethod(), request.getRequestURI(), ex.getMessage());
        return buildResponse(WebErrorCode.MALFORMED_REQUEST, WebErrorCode.MALFORMED_REQUEST.defaultHttpStatus(),
                missingValueArgs(ex), null);
    }

    /**
     * 请求参数类型不匹配。
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex,
                                                                HttpServletRequest request) {
        log.warn("请求参数类型不匹配 traceId={} method={} uri={} parameter={}", TraceContext.get(),
                request.getMethod(), request.getRequestURI(), ex.getName());
        return buildResponse(WebErrorCode.MALFORMED_REQUEST, WebErrorCode.MALFORMED_REQUEST.defaultHttpStatus(), null, null);
    }

    /**
     * 请求体无法解析。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnreadableBody(HttpMessageNotReadableException ex,
                                                                  HttpServletRequest request) {
        log.warn("请求体无法解析 traceId={} method={} uri={}", TraceContext.get(),
                request.getMethod(), request.getRequestURI());
        return buildResponse(WebErrorCode.MALFORMED_REQUEST, WebErrorCode.MALFORMED_REQUEST.defaultHttpStatus(), null, null);
    }

    /**
     * 静态资源不存在。
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoResource(NoResourceFoundException ex,
                                                              HttpServletRequest request) {
        log.warn("请求资源不存在 traceId={} method={} uri={}", TraceContext.get(),
                request.getMethod(), request.getRequestURI());
        return buildResponse(CommonErrorCode.NOT_FOUND, CommonErrorCode.NOT_FOUND.defaultHttpStatus(), null, null);
    }

    /**
     * 无匹配处理器。
     */
    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoHandler(NoHandlerFoundException ex,
                                                             HttpServletRequest request) {
        log.warn("请求资源不存在 traceId={} method={} uri={}", TraceContext.get(),
                request.getMethod(), request.getRequestURI());
        return buildResponse(CommonErrorCode.NOT_FOUND, CommonErrorCode.NOT_FOUND.defaultHttpStatus(), null, null);
    }

    /**
     * 请求方法不支持。
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex,
                                                                      HttpServletRequest request) {
        log.warn("请求方法不支持 traceId={} method={} uri={}", TraceContext.get(),
                request.getMethod(), request.getRequestURI());
        return buildResponse(WebErrorCode.METHOD_NOT_ALLOWED, WebErrorCode.METHOD_NOT_ALLOWED.defaultHttpStatus(), null, null);
    }

    /**
     * 媒体类型不支持。
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex,
                                                                         HttpServletRequest request) {
        log.warn("媒体类型不支持 traceId={} method={} uri={}", TraceContext.get(),
                request.getMethod(), request.getRequestURI());
        return buildResponse(WebErrorCode.UNSUPPORTED_MEDIA_TYPE, WebErrorCode.UNSUPPORTED_MEDIA_TYPE.defaultHttpStatus(),
                null, null);
    }

    /**
     * 无法产生可接受的响应；Accept 头无法协商时改由错误写出器直接输出 JSON，避免响应二次协商失败。
     */
    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public void handleMediaTypeNotAcceptable(HttpMediaTypeNotAcceptableException ex, HttpServletRequest request,
                                             HttpServletResponse response) throws IOException {
        log.warn("无法产生可接受的响应 traceId={} method={} uri={}", TraceContext.get(),
                request.getMethod(), request.getRequestURI());
        errorWriter.write(response, WebErrorCode.NOT_ACCEPTABLE);
    }

    /**
     * 上传内容超过大小限制。
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUploadSize(MaxUploadSizeExceededException ex,
                                                                 HttpServletRequest request) {
        log.warn("上传内容超过大小限制 traceId={} method={} uri={}", TraceContext.get(),
                request.getMethod(), request.getRequestURI());
        return buildResponse(WebErrorCode.PAYLOAD_TOO_LARGE, WebErrorCode.PAYLOAD_TOO_LARGE.defaultHttpStatus(), null, null);
    }

    /**
     * 未处理异常兜底：统一返回内部错误码，日志记录 traceId 与堆栈。
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnhandled(Exception ex, HttpServletRequest request) {
        log.error("未处理异常 traceId={} method={} uri={}", TraceContext.get(),
                request.getMethod(), request.getRequestURI(), ex);
        return buildResponse(CommonErrorCode.INTERNAL_ERROR, CommonErrorCode.INTERNAL_ERROR.defaultHttpStatus(), null, null);
    }

    private void logSnailException(SnailException ex, HttpServletRequest request) {
        // 5xx 系统故障记录堆栈，4xx 业务拒绝仅记录关键信息
        if (ex.getHttpStatus() >= 500) {
            log.error("系统异常 traceId={} method={} uri={} code={}", TraceContext.get(),
                    request.getMethod(), request.getRequestURI(), ex.getErrorCode().code(), ex);
            return;
        }
        log.warn("业务拒绝 traceId={} method={} uri={} code={}", TraceContext.get(),
                request.getMethod(), request.getRequestURI(), ex.getErrorCode().code());
    }

    private <T> ResponseEntity<ApiResponse<T>> buildResponse(ErrorCode errorCode, int status, Object[] args, T data) {
        Locale locale = SnailLocaleContext.getOrDefault(i18nProperties.getDefaultLocale());
        String message = messageResolver.resolve(errorCode.messageKey(), locale, args);
        ApiResponse<T> body = new ApiResponse<>(errorCode.code(), message, data, TraceContext.get(), Instant.now());
        return ResponseEntity.status(status)
                .header(SnailHeaders.CONTENT_LANGUAGE, locale.toLanguageTag())
                .body(body);
    }

    private List<FieldErrorItem> toFieldErrorItems(org.springframework.validation.BindingResult bindingResult) {
        List<FieldErrorItem> items = new ArrayList<>();
        for (FieldError fieldError : bindingResult.getFieldErrors()) {
            String code = stableCode(fieldError);
            items.add(new FieldErrorItem(fieldError.getField(), code,
                    resolveMessage(code, fieldError.getArguments(), fieldError.getDefaultMessage())));
        }
        for (ObjectError globalError : bindingResult.getGlobalErrors()) {
            String code = stableCode(globalError);
            items.add(new FieldErrorItem(globalError.getObjectName(), code,
                    resolveMessage(code, globalError.getArguments(), globalError.getDefaultMessage())));
        }
        return List.copyOf(items);
    }

    /**
     * 提取字段级稳定错误码：优先取约束原始消息模板中的注解消息 key（如 {@code snail.validation.enum-value}），
     * 否则取约束短名（codes 数组最后一项），兜底为校验错误码。
     */
    private String stableCode(ObjectError error) {
        ConstraintViolation<?> violation = findViolation(error);
        if (violation != null) {
            String fromTemplate = stableTemplateCode(violation.getMessageTemplate());
            if (fromTemplate != null) {
                return fromTemplate;
            }
        }
        return stableCode(error.getDefaultMessage(), error.getCodes());
    }

    /**
     * 方法参数校验错误：绑定约束时优先取 ConstraintViolation 的原始消息模板；否则按默认消息与 codes 推断。
     */
    private String stableCode(MessageSourceResolvable error) {
        ConstraintViolation<?> violation = findViolation(error);
        if (violation != null) {
            String fromTemplate = stableTemplateCode(violation.getMessageTemplate());
            if (fromTemplate != null) {
                return fromTemplate;
            }
        }
        return stableCode(error.getDefaultMessage(), error.getCodes());
    }

    private String stableCode(String defaultMessage, String[] codes) {
        if (defaultMessage != null) {
            String trimmed = defaultMessage.trim();
            Matcher template = KEY_TEMPLATE_PATTERN.matcher(trimmed);
            if (template.matches()) {
                return template.group(1);
            }
            if (MESSAGE_KEY_PATTERN.matcher(trimmed).matches()) {
                return trimmed;
            }
        }
        if (codes != null && codes.length > 0) {
            return codes[codes.length - 1];
        }
        return CommonErrorCode.VALIDATION_ERROR.code();
    }

    /**
     * 从约束原始消息模板提取稳定错误码：{@code {key}} 或裸 key 均按消息 key 处理，其他模板返回 null。
     */
    private static String stableTemplateCode(String template) {
        if (template == null) {
            return null;
        }
        String trimmed = template.trim();
        Matcher templateMatcher = KEY_TEMPLATE_PATTERN.matcher(trimmed);
        if (templateMatcher.matches()) {
            return templateMatcher.group(1);
        }
        return MESSAGE_KEY_PATTERN.matcher(trimmed).matches() ? trimmed : null;
    }

    /**
     * 取出 Spring 校验错误中保留的原始 ConstraintViolation；@Valid 绑定错误通过 ObjectError.unwrap 获取，
     * 方法级校验的 MessageSourceResolvable 通过其公开 getViolation() 获取，取不到时返回 null。
     */
    private static ConstraintViolation<?> findViolation(Object error) {
        if (error instanceof ObjectError objectError && objectError.contains(ConstraintViolation.class)) {
            return objectError.unwrap(ConstraintViolation.class);
        }
        if (!(error instanceof MessageSourceResolvable)) {
            return null;
        }
        try {
            Method getViolation = error.getClass().getMethod("getViolation");
            if (!getViolation.getDeclaringClass().getName()
                    .startsWith("org.springframework.validation.beanvalidation.")) {
                return null;
            }
            if (!getViolation.trySetAccessible()) {
                return null;
            }
            Object violation = getViolation.invoke(error);
            return violation instanceof ConstraintViolation<?> constraintViolation ? constraintViolation : null;
        } catch (NoSuchMethodException | InvocationTargetException | IllegalAccessException ex) {
            // Spring 内部错误类型不暴露原始约束时退回默认消息与 codes 推断
            return null;
        }
    }

    /**
     * 解析字段级本地化消息：先走项目 MessageSource，缺 key 时回退注解默认文案；
     * 默认文案仍为未解析的 {key} 模板时返回稳定 messageKey，不输出模板文本。
     */
    private String resolveMessage(String code, Object[] arguments, String defaultMessage) {
        String resolved = messageResolver.resolve(code, null, arguments, defaultMessage);
        return isUnresolvedKeyTemplate(resolved) ? code : resolved;
    }

    private String stableViolationCode(ConstraintViolation<?> violation) {
        String fromTemplate = stableTemplateCode(violation.getMessageTemplate());
        if (fromTemplate != null) {
            return fromTemplate;
        }
        if (violation.getConstraintDescriptor() != null) {
            return violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName();
        }
        return CommonErrorCode.VALIDATION_ERROR.code();
    }

    /**
     * 缺失值的占位参数：按异常类型取缺失项名称，未识别类型不传参数。
     */
    private static Object[] missingValueArgs(MissingRequestValueException ex) {
        if (ex instanceof MissingServletRequestParameterException parameterException) {
            return new Object[]{parameterException.getParameterName()};
        }
        if (ex instanceof MissingRequestHeaderException headerException) {
            return new Object[]{headerException.getHeaderName()};
        }
        if (ex instanceof MissingRequestCookieException cookieException) {
            return new Object[]{cookieException.getCookieName()};
        }
        if (ex instanceof MissingMatrixVariableException matrixVariableException) {
            return new Object[]{matrixVariableException.getVariableName()};
        }
        return null;
    }

    private String resolveViolationMessage(ConstraintViolation<?> violation, String code) {
        String resolved = messageResolver.resolve(code, null, null, violation.getMessage());
        return isUnresolvedKeyTemplate(resolved) ? code : resolved;
    }

    private static boolean isUnresolvedKeyTemplate(String message) {
        if (message == null) {
            return false;
        }
        String trimmed = message.trim();
        return KEY_TEMPLATE_PATTERN.matcher(trimmed).matches();
    }
}
