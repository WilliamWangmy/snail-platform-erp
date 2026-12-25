package com.snail.platform.framework.observability.logging;

import org.slf4j.MDC;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MDC 字段作用域辅助：只操作既有 SLF4J MDC，不引入新的 ThreadLocal，也不生成 traceId。
 */
public final class SnailMdcContext {

    /** 工具类不允许实例化。 */
    private SnailMdcContext() {
    }

    /**
     * 在当前线程临时写入一组日志字段；关闭作用域时按进入前的值恢复，原本不存在的键会被移除。
     * 空白值视为没有上下文并移除该键，避免日志出现无意义的占位或旧值残留。
     *
     * @param fields 要写入的字段，可为空
     * @return 可重复关闭的作用域
     */
    public static Scope open(Map<String, String> fields) {
        if (fields == null || fields.isEmpty()) {
            return Scope.EMPTY;
        }
        return new Scope(fields);
    }

    /** MDC 字段作用域，建议使用 try-with-resources 保证退出时恢复。 */
    public static final class Scope implements AutoCloseable {

        /** 空作用域，不触碰 MDC。 */
        private static final Scope EMPTY = new Scope(Map.of());

        /** 进入前的字段值；null 表示该键原本不存在，用于精确恢复而非简单清空。 */
        private final Map<String, String> previousValues = new LinkedHashMap<>();

        /** 是否已经关闭，保证 close 幂等，不重复覆盖外部后续写入。 */
        private boolean closed;

        /** 写入字段并记录原值；空白键名无法安全写入 MDC，直接跳过。 */
        private Scope(Map<String, String> fields) {
            for (Map.Entry<String, String> entry : fields.entrySet()) {
                String key = entry.getKey();
                if (!StringUtils.hasText(key)) {
                    continue;
                }
                String previous = MDC.get(key);
                previousValues.put(key, previous);
                if (StringUtils.hasText(entry.getValue())) {
                    MDC.put(key, entry.getValue());
                } else {
                    MDC.remove(key);
                }
            }
        }

        /** 恢复进入前的 MDC 状态；重复调用无副作用。 */
        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            for (Map.Entry<String, String> entry : previousValues.entrySet()) {
                if (entry.getValue() == null) {
                    MDC.remove(entry.getKey());
                } else {
                    MDC.put(entry.getKey(), entry.getValue());
                }
            }
        }
    }
}
