package com.snail.platform.iam.infrastructure.event;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.snail.platform.framework.event.EventPermanentException;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.OrgSnapshotMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.OrgSnapshotPo;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 组织快照投影支持：把 HRM 组织事件载荷落成 iam_org_snapshot 行。
 *
 * <p>语义约定：载荷契约破坏（缺主键/编码非法/状态或类型越界/路径格式非法）抛
 * {@link EventPermanentException} 直接死信；陈旧版本事件（payload.version 小于快照现有版本）
 * 告警跳过防乱序回退；节点移动导致物化路径变化时，按旧路径前缀重算全部后代路径。</p>
 */
@Component
public class OrgSnapshotProjectionSupport {

    /** 消费安全日志，仅记录受控标识。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(OrgSnapshotProjectionSupport.class);

    /** 组织类型白名单，与 iam_org_snapshot 的 CHECK 约束一致。 */
    private static final Set<String> ORG_TYPES =
            Set.of("GROUP", "LEGAL_ENTITY", "COMPANY", "FACTORY", "DEPARTMENT");

    /** 状态白名单，与 iam_org_snapshot 的 CHECK 约束一致。 */
    private static final Set<String> STATUSES = Set.of("ENABLED", "DISABLED");

    /** 物化路径格式：仅数字与斜杠，形如 /1/5/12/；同时防止 LIKE 通配符注入。 */
    private static final Pattern PATH_PATTERN = Pattern.compile("^(/[1-9][0-9]*)+/$");

    /** 模块级 Mapper 获取入口。 */
    private final IamPersistence persistence;

    /**
     * 创建投影支持。
     *
     * @param persistence IAM 持久化门面
     */
    public OrgSnapshotProjectionSupport(IamPersistence persistence) {
        this.persistence = persistence;
    }

    /**
     * 应用一条组织事件快照：存在则更新（乱序保护 + 子树路径重算），不存在则插入。
     *
     * @param tenantId 租户 ID
     * @param payload 组织事件载荷
     */
    public void apply(long tenantId, OrgSnapshotPayload payload) {
        validate(payload);
        OrgSnapshotMapper mapper = persistence.mapper(OrgSnapshotMapper.class);
        OrgSnapshotPo existing = mapper.selectOne(new LambdaQueryWrapper<OrgSnapshotPo>()
                .eq(OrgSnapshotPo::getTenantId, tenantId)
                .eq(OrgSnapshotPo::getOrgId, payload.organizationId()));
        String orgName = resolveOrgName(payload);
        if (existing == null) {
            insertSnapshot(mapper, tenantId, payload, orgName);
            return;
        }
        // 陈旧版本事件：组织版本号单调递增，小于快照版本说明乱序到达，跳过防回退
        Integer snapshotVersion = existing.getVersion();
        if (snapshotVersion != null && payload.version() < snapshotVersion) {
            LOGGER.warn("stale org snapshot event skipped, orgId={} payloadVersion={} snapshotVersion={}",
                    payload.organizationId(), payload.version(), snapshotVersion);
            return;
        }
        String oldPath = existing.getMaterializedPath();
        updateSnapshot(mapper, tenantId, payload, orgName);
        if (oldPath != null && !oldPath.equals(payload.materializedPath())) {
            rematerializeDescendants(mapper, tenantId, payload.organizationId(), oldPath,
                    payload.materializedPath());
        }
    }

    /**
     * 载荷契约校验：破坏即永久失败，重试不可能成功。
     *
     * @param payload 组织事件载荷
     */
    private static void validate(OrgSnapshotPayload payload) {
        if (payload == null || payload.organizationId() == null || payload.organizationId() <= 0
                || payload.code() == null || payload.code().isBlank()
                || payload.version() == null) {
            throw new EventPermanentException("organization snapshot payload misses organizationId/code/version");
        }
        if (payload.orgType() == null || !ORG_TYPES.contains(payload.orgType())) {
            throw new EventPermanentException("organization snapshot payload has invalid orgType");
        }
        if (payload.status() == null || !STATUSES.contains(payload.status())) {
            throw new EventPermanentException("organization snapshot payload has invalid status");
        }
        if (payload.materializedPath() == null || !PATH_PATTERN.matcher(payload.materializedPath()).matches()) {
            throw new EventPermanentException("organization snapshot payload has invalid materializedPath");
        }
    }

    /**
     * 插入新快照行。
     *
     * @param mapper 快照 Mapper
     * @param tenantId 租户 ID
     * @param payload 载荷
     * @param orgName 默认语言名称
     */
    private static void insertSnapshot(OrgSnapshotMapper mapper, long tenantId, OrgSnapshotPayload payload,
                                       String orgName) {
        OrgSnapshotPo po = new OrgSnapshotPo();
        po.setTenantId(tenantId);
        po.setOrgId(payload.organizationId());
        po.setParentOrgId(payload.parentId());
        po.setLegalEntityId(payload.legalEntityId());
        po.setOrgType(payload.orgType());
        po.setOrgCode(payload.code());
        po.setMaterializedPath(payload.materializedPath());
        po.setStatus(payload.status());
        po.setOrgName(orgName);
        po.setVersion(payload.version());
        mapper.insert(po);
        LOGGER.info("org snapshot created, orgId={} path={}", payload.organizationId(), payload.materializedPath());
    }

    /**
     * 更新快照行：显式 set 允许可空列（parentOrgId/legalEntityId）被清空，
     * 实体传空对象仅用于触发框架更新审计填充（updater_id/update_time）。
     *
     * @param mapper 快照 Mapper
     * @param tenantId 租户 ID
     * @param payload 载荷
     * @param orgName 默认语言名称
     */
    private static void updateSnapshot(OrgSnapshotMapper mapper, long tenantId, OrgSnapshotPayload payload,
                                       String orgName) {
        mapper.update(new OrgSnapshotPo(), new LambdaUpdateWrapper<OrgSnapshotPo>()
                .eq(OrgSnapshotPo::getTenantId, tenantId)
                .eq(OrgSnapshotPo::getOrgId, payload.organizationId())
                .set(OrgSnapshotPo::getParentOrgId, payload.parentId())
                .set(OrgSnapshotPo::getLegalEntityId, payload.legalEntityId())
                .set(OrgSnapshotPo::getOrgType, payload.orgType())
                .set(OrgSnapshotPo::getOrgCode, payload.code())
                .set(OrgSnapshotPo::getMaterializedPath, payload.materializedPath())
                .set(OrgSnapshotPo::getStatus, payload.status())
                .set(OrgSnapshotPo::getOrgName, orgName)
                .set(OrgSnapshotPo::getVersion, payload.version()));
        LOGGER.info("org snapshot updated, orgId={} path={} version={}",
                payload.organizationId(), payload.materializedPath(), payload.version());
    }

    /**
     * 重算后代物化路径：旧前缀替换为新前缀，保持后缀不变。
     *
     * @param mapper 快照 Mapper
     * @param tenantId 租户 ID
     * @param selfOrgId 本次移动的节点 ID（自身已更新，排除在外）
     * @param oldPath 移动前路径前缀
     * @param newPath 移动后路径前缀
     */
    private static void rematerializeDescendants(OrgSnapshotMapper mapper, long tenantId, Long selfOrgId,
                                                 String oldPath, String newPath) {
        // 路径经白名单校验仅含数字与斜杠，likeRight 前缀匹配无通配符注入风险
        List<OrgSnapshotPo> descendants = mapper.selectList(new LambdaQueryWrapper<OrgSnapshotPo>()
                .eq(OrgSnapshotPo::getTenantId, tenantId)
                .likeRight(OrgSnapshotPo::getMaterializedPath, oldPath)
                .ne(OrgSnapshotPo::getOrgId, selfOrgId));
        for (OrgSnapshotPo descendant : descendants) {
            String updatedPath = newPath + descendant.getMaterializedPath().substring(oldPath.length());
            mapper.update(new OrgSnapshotPo(), new LambdaUpdateWrapper<OrgSnapshotPo>()
                    .eq(OrgSnapshotPo::getTenantId, tenantId)
                    .eq(OrgSnapshotPo::getOrgId, descendant.getOrgId())
                    .set(OrgSnapshotPo::getMaterializedPath, updatedPath));
        }
        if (!descendants.isEmpty()) {
            LOGGER.info("org snapshot subtree rematerialized, orgId={} descendants={}",
                    selfOrgId, descendants.size());
        }
    }

    /**
     * 取默认语言（zh-CN）名称，缺失时取任意语言值；无名称时返回空。
     *
     * @param payload 载荷
     * @return 组织名称快照
     */
    private static String resolveOrgName(OrgSnapshotPayload payload) {
        Map<String, String> names = payload.names();
        if (names == null || names.isEmpty()) {
            return null;
        }
        String zh = names.get("zh-CN");
        return zh != null && !zh.isBlank() ? zh : names.values().iterator().next();
    }
}
