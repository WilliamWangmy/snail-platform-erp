package com.snail.platform.iam.infrastructure.event;

import java.util.Map;

/**
 * HRM 组织事件载荷窄视图（organization.created.v1 / organization.updated.v1）。
 *
 * <p>IAM 不依赖 hrm-api，按稳定字段名反序列化，未知字段忽略；
 * legalEntityId 与 materializedPath 由生产方按组织树现值计算后随事件携带。</p>
 *
 * @param organizationId 组织 ID
 * @param code 组织编码
 * @param parentId 上级组织 ID，根为空
 * @param orgType 组织类型
 * @param status 状态：ENABLED/DISABLED
 * @param version 组织行乐观锁版本
 * @param legalEntityId 所属法人组织 ID，可空
 * @param materializedPath 物化路径，形如 /1/5/12/
 * @param names 多语言名称映射
 */
public record OrgSnapshotPayload(
        Long organizationId,
        String code,
        Long parentId,
        String orgType,
        String status,
        Integer version,
        Long legalEntityId,
        String materializedPath,
        Map<String, String> names) {
}
