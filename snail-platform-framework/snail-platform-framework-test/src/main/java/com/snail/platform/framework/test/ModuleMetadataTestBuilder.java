package com.snail.platform.framework.test;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import com.snail.platform.framework.bootstrap.module.ModuleMetadata;

/**
 * 流式构造真实的 ModuleMetadata 测试数据，不校验、不补齐元数据语义，每次构建返回独立不可变值。
 */
public final class ModuleMetadataTestBuilder {

    /** 模块标识，默认使用入口传入的值。 */
    private final String id;

    /** 模块名称，默认空字符串。 */
    private String name = "";

    /** 提供能力列表，默认空列表。 */
    private List<String> provides = List.of();

    /** 强依赖列表，默认空列表。 */
    private List<String> requires = List.of();

    /** 弱依赖列表，默认空列表。 */
    private List<String> optionalRequires = List.of();

    /** 占用 Schema 列表，默认空列表。 */
    private List<String> schemas = List.of();

    /** Flyway 迁移路径，默认空字符串。 */
    private String migrations = "";

    private ModuleMetadataTestBuilder(String id) {
        this.id = id;
    }

    /**
     * 以指定模块标识创建构造器。
     *
     * @param id 模块标识，允许空字符串
     * @return 新的元数据测试构造器
     */
    public static ModuleMetadataTestBuilder module(String id) {
        return new ModuleMetadataTestBuilder(id);
    }

    /**
     * 覆盖模块名称。
     *
     * @param name 模块名称
     * @return 当前构造器
     */
    public ModuleMetadataTestBuilder name(String name) {
        this.name = name;
        return this;
    }

    /**
     * 以可变参数覆盖提供能力，按传入顺序构造成员列表。
     *
     * @param provides 提供能力
     * @return 当前构造器
     */
    public ModuleMetadataTestBuilder provides(String... provides) {
        return provides(Arrays.asList(provides));
    }

    /**
     * 覆盖提供能力列表。
     *
     * @param provides 提供能力列表，null 由真实 record 规范化为空列表
     * @return 当前构造器
     */
    public ModuleMetadataTestBuilder provides(Collection<String> provides) {
        this.provides = provides == null ? null : List.copyOf(provides);
        return this;
    }

    /**
     * 以可变参数覆盖强依赖。
     *
     * @param requires 强依赖列表
     * @return 当前构造器
     */
    public ModuleMetadataTestBuilder requires(String... requires) {
        return requires(Arrays.asList(requires));
    }

    /**
     * 覆盖强依赖列表。
     *
     * @param requires 强依赖列表，null 由真实 record 规范化为空列表
     * @return 当前构造器
     */
    public ModuleMetadataTestBuilder requires(Collection<String> requires) {
        this.requires = requires == null ? null : List.copyOf(requires);
        return this;
    }

    /**
     * 以可变参数覆盖弱依赖。
     *
     * @param optionalRequires 弱依赖列表
     * @return 当前构造器
     */
    public ModuleMetadataTestBuilder optionalRequires(String... optionalRequires) {
        return optionalRequires(Arrays.asList(optionalRequires));
    }

    /**
     * 覆盖弱依赖列表。
     *
     * @param optionalRequires 弱依赖列表，null 由真实 record 规范化为空列表
     * @return 当前构造器
     */
    public ModuleMetadataTestBuilder optionalRequires(Collection<String> optionalRequires) {
        this.optionalRequires = optionalRequires == null ? null : List.copyOf(optionalRequires);
        return this;
    }

    /**
     * 以可变参数覆盖占用 Schema。
     *
     * @param schemas Schema 列表
     * @return 当前构造器
     */
    public ModuleMetadataTestBuilder schemas(String... schemas) {
        return schemas(Arrays.asList(schemas));
    }

    /**
     * 覆盖占用 Schema 列表。
     *
     * @param schemas Schema 列表，null 由真实 record 规范化为空列表
     * @return 当前构造器
     */
    public ModuleMetadataTestBuilder schemas(Collection<String> schemas) {
        this.schemas = schemas == null ? null : List.copyOf(schemas);
        return this;
    }

    /**
     * 覆盖迁移路径。
     *
     * @param migrations Flyway 迁移路径
     * @return 当前构造器
     */
    public ModuleMetadataTestBuilder migrations(String migrations) {
        this.migrations = migrations;
        return this;
    }

    /**
     * 构造独立的真实元数据值。
     *
     * @return 使用当前字段值创建的 ModuleMetadata
     */
    public ModuleMetadata build() {
        return new ModuleMetadata(id, name, provides, requires, optionalRequires, schemas, migrations);
    }
}
