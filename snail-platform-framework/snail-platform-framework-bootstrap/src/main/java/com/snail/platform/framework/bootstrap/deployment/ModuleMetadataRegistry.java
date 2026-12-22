package com.snail.platform.framework.bootstrap.deployment;

import com.snail.platform.framework.bootstrap.module.ModuleMetadata;
import com.snail.platform.framework.bootstrap.module.ModuleMetadataLoader;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.util.StringUtils;

/**
 * 模块元数据注册表：按配置的资源位置扫描全部模块元数据文件，并按模块 id 建立索引。
 *
 * <p>每个 Starter 在 jar 内携带一份 META-INF/snail-module.yml 声明自身元数据
 * （id、provides、requires、optional-requires、schemas、migrations）。
 * 注册表负责把散落在各 jar 中的元数据收集为一张全量索引表，供装配阶段查询。
 * 遇到重复模块 id 视为工程缺陷，立即抛出异常终止装配。</p>
 */
public final class ModuleMetadataRegistry {

    /** 元数据文件解析器，将 YAML 输入流转换为 {@link ModuleMetadata}。 */
    private final ModuleMetadataLoader loader;

    /** Spring 资源模式解析器，支持 classpath*: 与通配符定位多个 jar 内的同名资源。 */
    private final ResourcePatternResolver resourceResolver;

    /** 待扫描的元数据资源位置模式列表，例如 classpath*:META-INF/snail-module.yml。 */
    private final List<String> metadataLocations;

    /**
     * 构建注册表实例。
     *
     * @param loader 元数据文件解析器
     * @param resourceResolver 资源模式解析器
     * @param metadataLocations 元数据资源位置模式列表
     */
    public ModuleMetadataRegistry(ModuleMetadataLoader loader,
                                  ResourcePatternResolver resourceResolver,
                                  List<String> metadataLocations) {
        this.loader = loader;
        this.resourceResolver = resourceResolver;
        this.metadataLocations = List.copyOf(metadataLocations);
    }

    /**
     * 扫描全部资源位置，加载所有模块元数据并按 id 建立索引。
     *
     * <p>索引保持首次扫描到的顺序（LinkedHashMap），保证装配报告输出顺序稳定。
     * 扫描位置无匹配资源时跳过；元数据文件解析失败时抛出异常；模块 id 缺失或重复时抛出异常。</p>
     *
     * @return 模块 id 到元数据的只读映射
     */
    public Map<String, ModuleMetadata> loadAll() {
        // 按插入顺序建索引，保证后续报告中的模块顺序与扫描顺序一致
        Map<String, ModuleMetadata> modulesById = new LinkedHashMap<>();
        // 逐个资源位置模式展开为具体资源并解析
        for (String location : metadataLocations) {
            try {
                // 将单个模式解析为一组具体资源（可能命中多个 jar 中的同名文件）
                Resource[] resources = resourceResolver.getResources(location);
                for (Resource resource : resources) {
                    // 打开并解析单个元数据文件
                    try (InputStream in = resource.getInputStream()) {
                        ModuleMetadata metadata = loader.load(in);
                        // 元数据缺失 id 视为无效声明，直接失败
                        if (metadata.id() == null || metadata.id().isBlank()) {
                            throw new IllegalStateException(
                                    "Module metadata without id: " + describe(resource));
                        }
                        // 首次遇到该 id 时登记；重复 id 视为工程缺陷
                        ModuleMetadata previous = modulesById.putIfAbsent(metadata.id(), metadata);
                        if (previous != null) {
                            throw new IllegalStateException("Duplicate module id: " + metadata.id()
                                    + " from " + describe(resource));
                        }
                    }
                }
            } catch (IOException e) {
                // 资源扫描或读取失败属于装配期硬错误，不允许带病启动
                throw new IllegalStateException("Failed to scan module metadata: " + location, e);
            }
        }
        // 返回只读视图，防止外部修改索引
        return Collections.unmodifiableMap(modulesById);
    }

    /**
     * 返回注册表实际扫描的资源位置列表。
     *
     * @return 只读资源位置列表
     */
    public List<String> metadataLocations() {
        return metadataLocations;
    }

    /**
     * 生成资源的可读描述，用于异常信息定位问题文件。
     *
     * @param resource 目标资源
     * @return 形如 file [jar:...!/META-INF/snail-module.yml] 的描述文本
     */
    private String describe(Resource resource) {
        try {
            // 优先输出完整 URL，便于定位到具体 jar 与路径
            return String.valueOf(resource.getURL());
        } catch (IOException e) {
            // URL 不可得时退化为资源描述字符串；StringUtils 保证空值安全
            return StringUtils.hasText(String.valueOf(resource)) ? String.valueOf(resource) : "unknown";
        }
    }
}
