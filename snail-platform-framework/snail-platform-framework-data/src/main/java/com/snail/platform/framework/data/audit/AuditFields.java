package com.snail.platform.framework.data.audit;

/**
 * 公共审计字段名约定：前五个常量是实体属性名，后五个是对应的数据库列名。
 */
public final class AuditFields {

    /** 创建人 ID 的实体属性名。 */
    public static final String CREATOR_ID = "creatorId";
    /** 创建人显示名的实体属性名。 */
    public static final String CREATOR_NAME = "creatorName";
    /** 创建时间的实体属性名。 */
    public static final String CREATE_TIME = "createTime";
    /** 更新人 ID 的实体属性名。 */
    public static final String UPDATER_ID = "updaterId";
    /** 更新时间的实体属性名。 */
    public static final String UPDATE_TIME = "updateTime";

    /** 创建人 ID 的数据库列名。 */
    public static final String CREATOR_ID_COLUMN = "creator_id";
    /** 创建人显示名的数据库列名。 */
    public static final String CREATOR_NAME_COLUMN = "creator_name";
    /** 创建时间的数据库列名。 */
    public static final String CREATE_TIME_COLUMN = "create_time";
    /** 更新人 ID 的数据库列名。 */
    public static final String UPDATER_ID_COLUMN = "updater_id";
    /** 更新时间的数据库列名。 */
    public static final String UPDATE_TIME_COLUMN = "update_time";

    /** 常量工具类，禁止实例化。 */
    private AuditFields() {
    }
}
