package com.snail.platform.framework.data.mybatis;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.inner.BlockAttackInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.snail.platform.framework.data.audit.SnailMetaObjectHandler;
import com.snail.platform.framework.data.datasource.ModuleDataAccess;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.tenant.SnailTenantLineHandler;
import com.snail.platform.framework.data.tenant.SnailTenantLineInnerInterceptor;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.filter.AnnotationTypeFilter;

/**
 * 为每个声明了 Mapper 的模块创建隔离的 MyBatis-Plus 会话工厂、会话模板与完整插件链。
 */
public final class MybatisModuleRegistry {

    /** 单页最大条数，与 core 的 PageLimits.MAX_PAGE_SIZE 保持一致，不允许放大。 */
    private static final long MAX_PAGE_SIZE = 200L;
    /** 模块 id 到持久化上下文的映射，按定义声明顺序保存。 */
    private final Map<String, ModuleMybatisContext> modules;

    /**
     * 构建全部模块持久化上下文；Mapper 类型重复归属不同模块或模块无有效数据入口时立即失败。
     *
     * @param dataSources 模块数据源注册表
     * @param definitions 业务模块显式声明的 Mapper 范围
     * @param metaObjectHandler 审计公共字段填充器
     * @param tenantHandler 租户处理器；为 null 表示本次未开启多租户
     */
    public MybatisModuleRegistry(
            ModuleDataSourceRegistry dataSources,
            List<ModuleMapperDefinition> definitions,
            SnailMetaObjectHandler metaObjectHandler,
            SnailTenantLineHandler tenantHandler) {
        if (dataSources == null || definitions == null || metaObjectHandler == null) {
            throw new IllegalArgumentException("dataSources, definitions and metaObjectHandler are required");
        }
        // 保持声明顺序，按模块稳定创建与遍历上下文
        LinkedHashMap<String, ModuleMybatisContext> contexts = new LinkedHashMap<>();
        // 记录每个 Mapper 接口归属的模块，用于检测跨模块重复注册
        LinkedHashMap<Class<?>, String> owners = new LinkedHashMap<>();
        for (ModuleMapperDefinition definition : definitions) {
            if (definition == null) {
                throw new IllegalArgumentException("mapper definition must not be null");
            }
            // 取模块数据入口：模块未启用或无 Schema 时 require 直接失败
            ModuleDataAccess access = dataSources.require(definition.moduleId());
            // 显式登记的 Mapper 与包扫描结果合并去重
            Set<Class<?>> mapperTypes = collectMapperTypes(definition);
            if (mapperTypes.isEmpty()) {
                throw new IllegalArgumentException(
                        "mapper definition for module " + definition.moduleId() + " declares no mapper interfaces");
            }
            for (Class<?> mapperType : mapperTypes) {
                String owner = owners.putIfAbsent(mapperType, definition.moduleId());
                // 同一 Mapper 只允许归属一个模块，跨模块重复声明立即失败
                if (owner != null && !owner.equals(definition.moduleId())) {
                    throw new IllegalArgumentException("Mapper " + mapperType.getName()
                            + " is declared by multiple modules: " + owner + ", " + definition.moduleId());
                }
            }
            ModuleMybatisContext context =
                    createContext(access, definition, mapperTypes, metaObjectHandler, tenantHandler);
            ModuleMybatisContext previous = contexts.putIfAbsent(definition.moduleId(), context);
            // 同一模块只允许声明一次 Mapper 注册范围
            if (previous != null) {
                throw new IllegalArgumentException("Duplicate mapper registration for module: " + definition.moduleId());
            }
        }
        this.modules = contexts;
    }

    /**
     * 为一个模块创建独立的 MyBatis 配置、插件链、会话工厂与会话模板。
     *
     * @param access 该模块的数据访问入口
     * @param definition 模块 Mapper 声明
     * @param mapperTypes 已收集并去重的 Mapper 接口
     * @param metaObjectHandler 审计公共字段填充器
     * @param tenantHandler 租户处理器，为 null 时不加入租户插件
     * @return 该模块的持久化上下文
     * @throws IllegalStateException 会话工厂创建失败
     */
    private static ModuleMybatisContext createContext(
            ModuleDataAccess access,
            ModuleMapperDefinition definition,
            Set<Class<?>> mapperTypes,
            SnailMetaObjectHandler metaObjectHandler,
            SnailTenantLineHandler tenantHandler) {
        MybatisConfiguration configuration = new MybatisConfiguration();
        // 下划线列名自动映射为驼峰属性
        configuration.setMapUnderscoreToCamelCase(true);
        // Instant 统一按 UTC 读写 DATETIME，不依赖 JVM 或数据库会话时区
        configuration.getTypeHandlerRegistry().register(Instant.class, new UtcInstantTypeHandler());
        for (Class<?> mapperType : mapperTypes) {
            // 注册显式声明与包扫描得到的 Mapper 接口
            configuration.addMapper(mapperType);
        }

        // MybatisConfiguration 初次取用全局配置时会登记默认实例，后续 setGlobalConfig 采用 putIfAbsent，
        // 因此必须在已登记的实例上装配处理器与数据库策略，不能另建一个实例后覆盖。
        GlobalConfig globalConfig = GlobalConfigUtils.getGlobalConfig(configuration);
        // 审计公共字段自动填充
        globalConfig.setMetaObjectHandler(metaObjectHandler);
        GlobalConfig.DbConfig dbConfig = globalConfig.getDbConfig();
        // 主键由数据库自增，并按 deleted = 1/0 约定启用逻辑删除
        dbConfig.setIdType(IdType.AUTO);
        dbConfig.setLogicDeleteField("deleted");
        dbConfig.setLogicNotDeleteValue("0");
        dbConfig.setLogicDeleteValue("1");

        SnailMybatisPlusInterceptor plugins = new SnailMybatisPlusInterceptor();
        List<com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor> chain = new ArrayList<>();
        // 即使实体未声明填充注解、MyBatis-Plus 不会调用填充器，也要在 SQL 生成前校验审计属性。
        chain.add(new SnailMybatisPlusInterceptor.AuditableEntityGuard());
        if (tenantHandler != null) {
            // 仅开启多租户时加入租户插件，并置于插件链首位
            chain.add(new SnailTenantLineInnerInterceptor(tenantHandler));
        }
        // 插件按官方建议顺序注册：租户 → 乐观锁 → 防全表更新删除 → 分页
        chain.add(new OptimisticLockerInnerInterceptor());
        chain.add(new BlockAttackInnerInterceptor());
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.MYSQL);
        // 单页上限固定为 MAX_PAGE_SIZE；overflow=false 时超过末页返回空结果而非回退末页
        pagination.setMaxLimit(MAX_PAGE_SIZE);
        pagination.setOverflow(false);
        chain.add(pagination);
        plugins.setInterceptors(chain);

        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        // 数据源绑定模块自己的逻辑数据入口，不共享直连主库的数据源
        factory.setDataSource(access.dataSource());
        // 使用 Spring 管理的事务工厂，让会话参与当前 Spring 事务
        factory.setTransactionFactory(new SpringManagedTransactionFactory());
        factory.setConfiguration(configuration);
        factory.setGlobalConfig(globalConfig);
        // 挂载自定义外层插件，由其调度上面的内部插件链
        factory.setPlugins(plugins);
        List<String> locations = definition.mapperLocations();
        if (!locations.isEmpty()) {
            // 仅当声明了 XML 位置时才加载，未声明时不扫描默认位置
            factory.setMapperLocations(resolveResources(locations));
        }
        try {
            // 构建会话工厂，并按模块单独包装线程安全的会话模板
            var sessionFactory = factory.getObject();
            SqlSessionTemplate template = new SqlSessionTemplate(sessionFactory);
            return new ModuleMybatisContext(access.moduleId(), sessionFactory, template, List.copyOf(mapperTypes));
        } catch (Exception failure) {
            // 统一包装初始化异常并指明失败模块，保留原始原因
            throw new IllegalStateException(
                    "Failed to create MyBatis-Plus context for module " + access.moduleId(), failure);
        }
    }

    /**
     * 解析 XML Mapper 资源位置，支持 classpath 通配符。
     *
     * @param locations 资源位置表达式
     * @return 按声明顺序汇总匹配到的资源
     * @throws IllegalArgumentException 资源位置非法或无法读取
     */
    private static Resource[] resolveResources(List<String> locations) {
        PathMatchingResourcePatternResolver resolver =
                new PathMatchingResourcePatternResolver(MybatisModuleRegistry.class.getClassLoader());
        List<Resource> resources = new ArrayList<>();
        try {
            for (String location : locations) {
                // 汇总各位置匹配到的 XML 资源，保持声明顺序
                resources.addAll(List.of(resolver.getResources(location)));
            }
        } catch (IOException failure) {
            throw new IllegalArgumentException("Invalid mapperLocations: " + locations, failure);
        }
        return resources.toArray(Resource[]::new);
    }

    /**
     * 合并显式登记的 Mapper 与 basePackages 下扫描到的 Mapper 接口。
     *
     * @param definition 模块 Mapper 声明
     * @return 去重后的 Mapper 接口集合，保持发现顺序
     */
    private static Set<Class<?>> collectMapperTypes(ModuleMapperDefinition definition) {
        // 以显式 mapperTypes 为初始集合并保留声明顺序
        LinkedHashSet<Class<?>> mapperTypes = new LinkedHashSet<>(definition.mapperTypes());
        if (!definition.basePackages().isEmpty()) {
            for (String basePackage : definition.basePackages()) {
                for (Class<?> candidate : scanMappers(basePackage)) {
                    mapperTypes.add(candidate);
                }
            }
        }
        return mapperTypes;
    }

    /**
     * 扫描指定包下带 {@code @Mapper} 注解的独立接口。
     *
     * @param basePackage 基础包名
     * @return 扫描到的 Mapper 接口
     * @throws IllegalStateException 扫描到的类无法加载
     */
    private static Set<Class<?>> scanMappers(String basePackage) {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false) {
                    /**
                     * 仅将可独立加载的接口识别为 Mapper 候选。
                     *
                     * @param beanDefinition 扫描候选元数据
                     * @return 独立接口返回 true
                     */
                    @Override
                    protected boolean isCandidateComponent(AnnotatedBeanDefinition beanDefinition) {
                        // 仅接受可独立加载的接口，排除具体类与非静态内部类型
                        return beanDefinition.getMetadata().isInterface() && beanDefinition.getMetadata().isIndependent();
                    }
                };
        scanner.addIncludeFilter(new AnnotationTypeFilter(Mapper.class));
        LinkedHashSet<Class<?>> found = new LinkedHashSet<>();
        for (var candidate : scanner.findCandidateComponents(basePackage)) {
            try {
                // 不初始化类，仅取得 Class 引用用于 Mapper 注册
                found.add(Class.forName(candidate.getBeanClassName(), false, MybatisModuleRegistry.class.getClassLoader()));
            } catch (ClassNotFoundException failure) {
                throw new IllegalStateException("Cannot load mapper class: " + candidate.getBeanClassName(), failure);
            }
        }
        return found;
    }

    /**
     * 查询模块持久化上下文。
     *
     * @param moduleId 模块 id
     * @return 上下文，未注册 Mapper 的模块返回空
     */
    public Optional<ModuleMybatisContext> find(String moduleId) {
        return Optional.ofNullable(modules.get(moduleId));
    }

    /**
     * 获取模块持久化上下文，不存在时快速失败。
     *
     * @param moduleId 模块 id
     * @return 上下文
     * @throws IllegalArgumentException 模块没有注册 Mapper 上下文
     */
    public ModuleMybatisContext require(String moduleId) {
        ModuleMybatisContext context = modules.get(moduleId);
        if (context == null) {
            throw new IllegalArgumentException("No MyBatis module context for module: " + moduleId);
        }
        return context;
    }

    /**
     * 获取全部已构建的模块上下文。
     *
     * @return 按声明顺序排列的不可变映射
     */
    public Map<String, ModuleMybatisContext> modules() {
        // 返回不可修改视图，避免调用方改动内部映射
        return Collections.unmodifiableMap(modules);
    }
}
