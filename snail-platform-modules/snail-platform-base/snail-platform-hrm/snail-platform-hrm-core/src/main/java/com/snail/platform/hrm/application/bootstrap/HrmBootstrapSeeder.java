package com.snail.platform.hrm.application.bootstrap;

import com.snail.platform.framework.security.task.IdentityScope;
import com.snail.platform.framework.security.task.SystemIdentityManager;
import com.snail.platform.hrm.application.domain.OrganizationData;
import com.snail.platform.hrm.application.repository.OrganizationRepository;
import com.snail.platform.hrm.config.HrmProperties;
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
    /** 组织主数据仓库。 */
    private final OrganizationRepository organizations;

    /**
     * 创建 HRM 启动种子执行器。
     *
     * @param properties HRM 配置
     * @param identityManager 系统主体管理器
     * @param organizations 组织主数据仓库
     */
    public HrmBootstrapSeeder(HrmProperties properties, SystemIdentityManager identityManager,
                              OrganizationRepository organizations) {
        this.properties = properties;
        this.identityManager = identityManager;
        this.organizations = organizations;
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
            List<Long> existing = organizations.findIdsByOrgType(cfg.getTenantId(), "LEGAL_ENTITY");
            if (!existing.isEmpty()) {
                return;
            }
            OrganizationData organization = new OrganizationData();
            organization.setTenantId(cfg.getTenantId());
            organization.setOrgType("LEGAL_ENTITY");
            organization.setCode(cfg.getLegalEntityCode());
            organization.setStatus("ENABLED");
            organization.setSortOrder(0);
            OrganizationData created = organizations.insert(organization);
            LOGGER.info("hrm bootstrap legal entity created: id={}, tenantId={}, code={}",
                    created.getId(), cfg.getTenantId(), cfg.getLegalEntityCode());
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
