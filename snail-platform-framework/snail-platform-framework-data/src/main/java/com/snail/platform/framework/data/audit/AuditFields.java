package com.snail.platform.framework.data.audit;

import org.apache.ibatis.reflection.MetaObject;

import java.util.List;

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

    /** 实体可声明的全部审计属性名，按填充顺序排列。 */
    public static final List<String> DECLARABLE_AUDIT_FIELDS = List.of(
            CREATOR_ID, CREATOR_NAME, CREATE_TIME, UPDATER_ID, UPDATE_TIME);

    /** 常量工具类，禁止实例化。 */
    private AuditFields() {
    }

    /**
     * 校验实体具备本次审计写入所需的可读写 JavaBean 属性。
     * 继承自父类的属性同样由 MetaObject 识别；缺失属性时必须在 SQL 执行前失败。
     *
     * @param metaObject 实体元对象
     * @param fields 本次必须写入的审计属性名
     * @throws IllegalStateException 属性缺失、只读或没有读取器时抛出
     */
    public static void requireAuditableProperties(MetaObject metaObject, String... fields) {
        for (String field : fields) {
            if (!metaObject.hasSetter(field) || !metaObject.hasGetter(field)) {
                throw new IllegalStateException("Audit property '" + field
                        + "' requires readable and writable accessors; refusing to use database defaults");
            }
        }
    }
}
