package com.snail.platform.hrm.application.bootstrap;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.framework.security.task.IdentityScope;
import com.snail.platform.framework.security.task.SystemIdentityManager;
import com.snail.platform.hrm.config.HrmProperties;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistence;
import com.snail.platform.hrm.infrastructure.persistence.mapper.organization.OrganizationMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.organization.OrganizationPo;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

/**
 * HRM 启动种子：全新环境补缺一个默认法人组织（LEGAL_ENTITY），供 IAM 默认租户绑定
 * default_legal_entity_id，进而满足 JWT 契约对 legal_entity_id 正整数声明的要求。
 *
 * <p>法人主数据归属 HRM，IAM 仅通过逻辑引用使用该 ID，避免跨库直写；
 * 已有法人组织时跳过，绝不覆盖人工维护的组织树。</p>
 */
@Component
public class HrmBootstrapSeeder implements ApplicationRunner, Ordered {

    /** 种子安全日志：只记录组织编码与 ID。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(HrmBootstrapSeeder.class);

    /** HRM 配置，提供启动种子参数。 */
    private final HrmProperties properties;
    /** 系统主体管理器：为种子写入打开受控租户作用域。 */
    private final SystemIdentityManager identityManager;
    /** HRM 持久化门面：只访问 HRM 模块自己的数据源。 */
    private final HrmPersistence persistence;

    /**
     * 创建 HRM 启动种子执行器。
     *
     * @param properties HRM 配置
     * @param identityManager 系统主体管理器
     * @param persistence HRM 持久化门面
     */
    public HrmBootstrapSeeder(HrmProperties properties, SystemIdentityManager identityManager,
                              HrmPersistence persistence) {
        this.properties = properties;
        this.identityManager = identityManager;
        this.persistence = persistence;
    }

    /**
     * 在目标租户下确保至少存在一个启用的法人组织；已存在即幂等跳过。
     *
     * @param args 应用启动参数，本执行器不使用
     */
    @Override
    public void run(ApplicationArguments args) {
        HrmProperties.Bootstrap cfg = properties.getBootstrap();
        if (!cfg.isEnabled()) {
            LOGGER.info("hrm bootstrap seeder skipped: snail.hrm.bootstrap.enabled=false");
            return;
        }
        if (!identityManager.isConfigured()) {
            LOGGER.warn("hrm bootstrap seeder skipped: snail.security.system-principal is not configured");
            return;
        }
        try (IdentityScope scope = identityManager.openForTenant(cfg.getTenantId())) {
            OrganizationMapper mapper = persistence.mapper(OrganizationMapper.class);
            List<OrganizationPo> existing = mapper.selectList(new LambdaQueryWrapper<OrganizationPo>()
                    .eq(OrganizationPo::getTenantId, cfg.getTenantId())
                    .eq(OrganizationPo::getOrgType, "LEGAL_ENTITY")
                    .eq(OrganizationPo::getDeleted, 0)
                    .orderByAsc(OrganizationPo::getId));
            if (!existing.isEmpty()) {
                return;
            }
            OrganizationPo po = new OrganizationPo();
            po.setTenantId(cfg.getTenantId());
            po.setOrgType("LEGAL_ENTITY");
            po.setCode(cfg.getLegalEntityCode());
            po.setStatus("ENABLED");
            po.setSortOrder(0);
            mapper.insert(po);
            LOGGER.info("hrm bootstrap legal entity created: id={}, tenantId={}, code={}",
                    po.getId(), cfg.getTenantId(), cfg.getLegalEntityCode());
        }
    }

    /**
     * 排在 IAM 启动种子（HIGHEST_PRECEDENCE + 100）之前，确保 IAM 绑定默认法人时组织已存在。
     *
     * @return 有序值
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 90;
    }
}
