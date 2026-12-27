package com.snail.platform.iam.starter;

import com.snail.platform.framework.data.DataAutoConfiguration;
import com.snail.platform.framework.data.SnailMybatisAutoConfiguration;
import com.snail.platform.framework.data.mybatis.ModuleMapperDefinition;
import com.snail.platform.framework.event.config.SnailEventAutoConfiguration;
import com.snail.platform.framework.i18n.I18nAutoConfiguration;
import com.snail.platform.framework.security.SecurityAutoConfiguration;
import com.snail.platform.iam.config.IamModule;
import com.snail.platform.iam.config.IamProperties;
import com.snail.platform.iam.domain.PasswordPolicy;
import java.util.List;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;

/**
 * 身份与访问管理系统 Starter 自动装配入口：启用 IAM 配置、扫描模块组件并声明本模块 Mapper 范围。
 *
 * <p>装配顺序排在 Data/Mybatis/Security/I18n/Event 之后，保证模块数据源、
 * 安全链、事件资源均已就绪；AUTO 配置不自行创建数据源或事务管理器。</p>
 */
@AutoConfiguration(after = {DataAutoConfiguration.class, SnailMybatisAutoConfiguration.class,
        SecurityAutoConfiguration.class, I18nAutoConfiguration.class, SnailEventAutoConfiguration.class})
@EnableConfigurationProperties(IamProperties.class)
@ComponentScan(basePackages = {"com.snail.platform.iam.application", "com.snail.platform.iam.config",
        "com.snail.platform.iam.domain", "com.snail.platform.iam.infrastructure"})
public class IamAutoConfiguration {

    /**
     * 按配置构建密码策略；强度、锁定与 HMAC 密钥参数均来自 snail.iam.password.*。
     *
     * @param properties IAM 配置
     * @return 密码策略
     */
    @Bean
    public PasswordPolicy iamPasswordPolicy(IamProperties properties) {
        IamProperties.Password password = properties.getPassword();
        return new PasswordPolicy(password.getMinLength(), password.getHistoryCount(),
                password.getExpiryDays(), password.getMaxFailedAttempts(),
                password.getLockMinutes(), password.getHmacKey());
    }

    /**
     * 声明 IAM 模块的 Mapper 包与 XML 位置。
     *
     * @return Mapper 注册定义
     */
    @Bean
    public ModuleMapperDefinition iamModuleMapperDefinition() {
        return new ModuleMapperDefinition(
                IamModule.MODULE_ID,
                List.of("com.snail.platform.iam.infrastructure.persistence.mapper"),
                List.of("classpath*:mapper/iam/**/*.xml"),
                List.of());
    }
}
