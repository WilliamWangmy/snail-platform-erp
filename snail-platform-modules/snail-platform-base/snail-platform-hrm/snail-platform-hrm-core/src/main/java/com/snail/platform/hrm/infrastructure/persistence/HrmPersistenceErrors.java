package com.snail.platform.hrm.infrastructure.persistence;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import java.util.function.Supplier;
import org.springframework.dao.ConcurrencyFailureException;

/**
 * 持久化并发异常翻译：死锁、锁等待超时等可重试冲突统一映射为稳定错误码，不泄漏底层 SQL 信息。
 */
public final class HrmPersistenceErrors {

    /** 工具类禁止实例化。 */
    private HrmPersistenceErrors() {
    }

    /**
     * 执行持久化动作并翻译并发冲突异常。
     *
     * @param action 数据访问动作
     * @param <T> 返回类型
     * @return 动作结果
     */
    public static <T> T translate(Supplier<T> action) {
        try {
            return action.get();
        } catch (BizException ex) {
            throw ex;
        } catch (ConcurrencyFailureException ex) {
            throw new BizException(HrmErrorCode.PERSISTENCE_CONCURRENT_CONFLICT);
        }
    }
}
