package com.snail.platform.framework.core.validation;

/**
 * 通用校验分组接口。
 */
public final class ValidationGroups {

    private ValidationGroups() {
    }

    /** 创建场景校验分组。 */
    public interface Create {
    }

    /** 更新场景校验分组。 */
    public interface Update {
    }

    /** 查询场景校验分组。 */
    public interface Query {
    }

    /** 删除场景校验分组。 */
    public interface Delete {
    }
}
