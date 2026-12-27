package com.snail.platform.framework.web.operationlog;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.expression.Expression;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.SimpleEvaluationContext;

/**
 * 操作日志切面：环绕标注了 {@link OperationLog} 的方法，组装记录并经 Sink 发布。
 *
 * <p>异常透传不吞；记录与发布全程兜底异常，任何失败仅 WARN 降级，绝不影响业务结果。</p>
 */
@Aspect
public class OperationLogAspect {

    /** 日志。 */
    private static final Logger log = LoggerFactory.getLogger(OperationLogAspect.class);

    /** Sink 提供者，缺失时仅 DEBUG 跳过落库。 */
    private final ObjectProvider<OperationLogSink> sinks;
    /** 操作主体提供者，缺失时操作者字段记空。 */
    private final ObjectProvider<OperationLogPrincipalProvider> principals;
    /** 配置。 */
    private final OperationLogProperties properties;
    /** SpEL 解析器。 */
    private final SpelExpressionParser parser = new SpelExpressionParser();
    /** 目标 ID 表达式缓存，键为方法声明串。 */
    private final Map<String, Expression> expressionCache = new ConcurrentHashMap<>();

    /**
     * 创建切面。
     *
     * @param sinks Sink 提供者
     * @param principals 操作主体提供者
     * @param properties 配置
     */
    public OperationLogAspect(ObjectProvider<OperationLogSink> sinks,
                              ObjectProvider<OperationLogPrincipalProvider> principals,
                              OperationLogProperties properties) {
        this.sinks = sinks;
        this.principals = principals;
        this.properties = properties;
    }

    /**
     * 环绕通知：执行目标方法并发布 SUCCESS/FAILURE 记录；异常透传不吞。
     *
     * @param joinPoint 连接点
     * @param operationLog 方法上的注解
     * @return 业务返回值
     * @throws Throwable 业务异常原样透传
     */
    @Around(value = "@annotation(operationLog)", argNames = "joinPoint,operationLog")
    public Object around(ProceedingJoinPoint joinPoint, OperationLog operationLog) throws Throwable {
        long start = System.nanoTime();
        try {
            Object result = joinPoint.proceed();
            publish(joinPoint, operationLog, "SUCCESS", elapsedMs(start), null);
            return result;
        } catch (Throwable failure) {
            publish(joinPoint, operationLog, "FAILURE", elapsedMs(start), failure.getClass().getSimpleName());
            throw failure;
        }
    }

    /**
     * 组装并发布记录；任何异常仅 WARN 降级。
     *
     * @param joinPoint 连接点
     * @param operationLog 注解
     * @param result 结果 SUCCESS/FAILURE
     * @param elapsedMs 耗时毫秒
     * @param failureHint 失败提示（异常类名），成功为 null
     */
    private void publish(ProceedingJoinPoint joinPoint, OperationLog operationLog,
                         String result, long elapsedMs, String failureHint) {
        try {
            OperationLogSink sink = sinks.getIfAvailable();
            if (sink == null) {
                log.debug("operation-log: no sink available, skip {}#{}", operationLog.module(), operationLog.action());
                return;
            }
            OperationLogPrincipalProvider principal = principals.getIfAvailable();
            Long accountId = principal == null ? null : principal.currentAccountId();
            String displayName = principal == null ? null : principal.currentDisplayName();
            String args = serializeArgs(joinPoint, operationLog);
            sink.publish(new OperationLogRecord(operationLog.module(), operationLog.action(),
                    operationLog.targetType(), resolveTargetId(joinPoint, operationLog), args,
                    accountId, displayName, result, failureHint, elapsedMs, traceId()));
        } catch (Throwable degraded) {
            log.warn("operation-log: publish degraded, module={} action={} error={}",
                    operationLog.module(), operationLog.action(), degraded.toString());
        }
    }

    /**
     * 参数摘要序列化：逐参转 JSON 树、按注解与默认集合掩码、拼接为 JSON 数组并截断。
     *
     * @param joinPoint 连接点
     * @param operationLog 注解
     * @return 掩码后截断的 JSON 数组字符串
     */
    private String serializeArgs(ProceedingJoinPoint joinPoint, OperationLog operationLog) {
        Object[] args = joinPoint.getArgs();
        Set<String> masked = new java.util.LinkedHashSet<>(properties.getMaskedKeys());
        for (String extra : operationLog.mask()) {
            masked.add(extra);
        }
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < args.length; i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append(OperationLogJson.maskedJson(args[i], masked));
        }
        json.append(']');
        return truncate(json.toString());
    }

    /**
     * 求值目标 ID SpEL：变量以 #a0…#aN 绑定方法参数，求值失败或未配置返回 null。
     *
     * @param joinPoint 连接点
     * @param operationLog 注解
     * @return 目标 ID 字符串，可空
     */
    private String resolveTargetId(ProceedingJoinPoint joinPoint, OperationLog operationLog) {
        String spel = operationLog.targetSpEL();
        if (spel == null || spel.isBlank()) {
            return null;
        }
        try {
            MethodSignature signature = (MethodSignature) joinPoint.getSignature();
            String cacheKey = signature.getMethod().toGenericString() + "|" + spel;
            Expression expression = expressionCache.computeIfAbsent(cacheKey, k -> parser.parseExpression(spel));
            SimpleEvaluationContext context = SimpleEvaluationContext.forReadOnlyDataBinding().build();
            Object[] args = joinPoint.getArgs();
            for (int i = 0; i < args.length; i++) {
                context.setVariable("a" + i, args[i]);
            }
            Object value = expression.getValue(context);
            return value == null ? null : String.valueOf(value);
        } catch (Exception ignored) {
            // 表达式非法或求值失败不影响记录本体
            return null;
        }
    }

    /**
     * 截断摘要至配置上限，超限追加省略标记。
     *
     * @param text 原文
     * @return 截断后文本
     */
    private String truncate(String text) {
        int limit = properties.getMaxDetailLength();
        if (text.length() <= limit) {
            return text;
        }
        return text.substring(0, limit) + "...(truncated)";
    }

    /**
     * 计算耗时毫秒。
     *
     * @param startNanos 起始纳秒
     * @return 毫秒数
     */
    private long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    /**
     * 取链路追踪 ID；上下文缺失为 null。
     *
     * @return traceId，可空
     */
    private String traceId() {
        try {
            return com.snail.platform.framework.core.context.TraceContext.get();
        } catch (Exception ignored) {
            return null;
        }
    }
}
