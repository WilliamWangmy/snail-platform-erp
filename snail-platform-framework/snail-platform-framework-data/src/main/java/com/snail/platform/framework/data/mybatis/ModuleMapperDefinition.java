package com.snail.platform.framework.data.mybatis;

import java.util.List;
import java.util.Objects;

/**
 * 业务模块声明的 Mapper 注册范围，不通过模块 id 推测包名。
 *
 * @param moduleId 已启用且拥有 Schema 的模块 id
 * @param basePackages 扫描带 {@code @Mapper} 注解接口的基础包
 * @param mapperLocations MyBatis XML 资源位置，支持 classpath 通配符
 * @param mapperTypes 显式注册的 Mapper 接口，可不带 {@code @Mapper} 注解
 */
public record ModuleMapperDefinition(
        String moduleId, List<String> basePackages, List<String> mapperLocations, List<Class<?>> mapperTypes) {

    /**
     * 校验并冻结声明：moduleId 必填，字符串列表去首尾空白且不得含空值，mapperTypes 只允许接口。
     *
     * @throws IllegalArgumentException moduleId 为空白、列表含空值或 mapperTypes 含非接口类型
     */
    public ModuleMapperDefinition {
        if (moduleId == null || moduleId.isBlank()) {
            throw new IllegalArgumentException("moduleId must not be blank");
        }
        // 规范化字符串列表并做防御性拷贝，null 视为空列表
        basePackages = copyStrings(basePackages, "basePackages");
        mapperLocations = copyStrings(mapperLocations, "mapperLocations");
        // mapperTypes 为 null 视为未显式声明；拷贝避免外部修改影响本定义
        mapperTypes = mapperTypes == null ? List.of() : List.copyOf(mapperTypes);
        for (Class<?> mapperType : mapperTypes) {
            // 显式注册只接受接口类型，拒绝 null 或具体类
            if (mapperType == null || !mapperType.isInterface()) {
                throw new IllegalArgumentException("mapperTypes must contain interfaces only");
            }
        }
    }

    /**
     * 拷贝字符串列表并去除首尾空白。
     *
     * @param values 原始列表，可为空
     * @param name 用于报错的参数名
     * @return 不可变列表；values 为 null 时返回空列表
     * @throws NullPointerException 列表含 null 元素
     * @throws IllegalArgumentException 去空白后存在空串
     */
    private static List<String> copyStrings(List<String> values, String name) {
        if (values == null) {
            return List.of();
        }
        // 元素不得为 null；去空白后不得为空串
        List<String> copy = values.stream().map(Objects::requireNonNull).map(String::trim).toList();
        if (copy.stream().anyMatch(String::isEmpty)) {
            throw new IllegalArgumentException(name + " must not contain blank values");
        }
        return List.copyOf(copy);
    }
}
