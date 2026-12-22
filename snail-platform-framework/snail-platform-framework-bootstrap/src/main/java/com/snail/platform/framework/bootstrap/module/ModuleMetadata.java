package com.snail.platform.framework.bootstrap.module;

import java.util.List;

/**
 * 模块元数据模型，对应每个 Starter 的 META-INF/snail-module.yml。
 *
 * @param id 模块唯一标识（如 snail-erp-purchase）
 * @param name 模块中文名称
 * @param provides 对外提供的能力
 * @param requires 强依赖模块 ID 列表
 * @param optionalRequires 弱依赖模块 ID 列表
 * @param schemas 模块使用的数据库 Schema
 * @param migrations Flyway 迁移脚本位置
 */
public record ModuleMetadata(
        String id,
        String name,
        List<String> provides,
        List<String> requires,
        List<String> optionalRequires,
        List<String> schemas,
        String migrations) {

    public ModuleMetadata {
        provides = provides == null ? List.of() : List.copyOf(provides);
        requires = requires == null ? List.of() : List.copyOf(requires);
        optionalRequires = optionalRequires == null ? List.of() : List.copyOf(optionalRequires);
        schemas = schemas == null ? List.of() : List.copyOf(schemas);
    }
}
