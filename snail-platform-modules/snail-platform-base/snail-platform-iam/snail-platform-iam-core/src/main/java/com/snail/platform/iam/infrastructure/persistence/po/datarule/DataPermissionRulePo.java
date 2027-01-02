package com.snail.platform.iam.infrastructure.persistence.po.datarule;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.iam.infrastructure.persistence.po.common.AuditablePo;
import java.util.ArrayList;
import java.util.List;
import org.apache.ibatis.type.JdbcType;

/**
 * 数据权限规则持久化对象，对应 iam_data_permission_rule；scope_ids 以 JSON 数组落库，
 * 数组成员合法性由服务层校验（CHECK 无法约束数组成员）。
 */
@TableName("iam_data_permission_rule")
public class DataPermissionRulePo extends AuditablePo {

    /** 主体类型（ACCOUNT/ROLE）。 */
    private String principalType;

    /** 主体 ID（账号 ID 或角色 ID），多态逻辑引用。 */
    private Long principalId;

    /** 业务域编码。 */
    private String domain;

    /** 资源类型编码。 */
    private String resourceType;

    /** 范围类型（6 种之一）。 */
    private String scopeType;

    /**
     * 集合类范围 ID 的 JSON 数组文本，其余类型为空。
     *
     * <p>更新必须强制写回（ALWAYS）：范围从集合类切到 DEPARTMENT/ALL/SELF 时要把该列清成 NULL，
     * 默认 NOT_NULL 策略会跳过 null 字段，导致旧值残留并违反 chk_data_rule_scope_ids 约束。</p>
     */
    @TableField(value = "scope_ids", updateStrategy = FieldStrategy.ALWAYS, jdbcType = JdbcType.VARCHAR)
    private String scopeIds;

    /** 优先级，数值越小越优先。 */
    private Integer priority;

    /** 状态（ENABLED/DISABLED）。 */
    private String status;

    public String getPrincipalType() {
        return principalType;
    }

    public void setPrincipalType(String principalType) {
        this.principalType = principalType;
    }

    public Long getPrincipalId() {
        return principalId;
    }

    public void setPrincipalId(Long principalId) {
        this.principalId = principalId;
    }

    public String getDomain() {
        return domain;
    }

    public void setDomain(String domain) {
        this.domain = domain;
    }

    public String getResourceType() {
        return resourceType;
    }

    public void setResourceType(String resourceType) {
        this.resourceType = resourceType;
    }

    public String getScopeType() {
        return scopeType;
    }

    public void setScopeType(String scopeType) {
        this.scopeType = scopeType;
    }

    public String getScopeIds() {
        return scopeIds;
    }

    public void setScopeIds(String scopeIds) {
        this.scopeIds = scopeIds;
    }

    public Integer getPriority() {
        return priority;
    }

    public void setPriority(Integer priority) {
        this.priority = priority;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    /**
     * 将 JSON 数组文本解析为 Long 列表；空文本返回 null，解析失败返回 null（调用方拒绝）。
     *
     * @return ID 列表；无配置或非法时返回 null
     */
    public List<Long> getScopeIdsAsList() {
        if (scopeIds == null || scopeIds.isBlank()) {
            return null;
        }
        try {
            // scope_ids 为受控 JSON 数组，元素均为整数；使用 Jackson 最小解析避免引入强依赖
            List<Long> ids = new ArrayList<>();
            com.fasterxml.jackson.databind.JsonNode node =
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(scopeIds);
            if (!node.isArray()) {
                return null;
            }
            node.forEach(n -> ids.add(n.asLong()));
            return ids;
        } catch (Exception ex) {
            // 解析失败按非法配置处理，由裁决器失败关闭
            return null;
        }
    }

    /**
     * 将 ID 列表序列化为 JSON 数组文本。
     *
     * @param ids ID 列表，可为空（清空集合范围）
     */
    public void setScopeIdsFromList(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            this.scopeIds = null;
            return;
        }
        try {
            this.scopeIds = new com.fasterxml.jackson.databind.ObjectMapper()
                    .writeValueAsString(new ArrayList<>(ids));
        } catch (Exception ex) {
            // 序列化失败视为非法输入，置空交由服务层校验拒绝
            this.scopeIds = null;
        }
    }
}
