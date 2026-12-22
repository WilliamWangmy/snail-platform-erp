package com.snail.platform.framework.bootstrap.module;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

/**
 * 读取 META-INF/snail-module.yml 并转换为模块元数据。
 */
public final class ModuleMetadataLoader {

    public static final String DEFAULT_RESOURCE = "META-INF/snail-module.yml";

    public ModuleMetadata loadResource(ClassLoader classLoader, String resource) {
        try (InputStream in = classLoader.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalArgumentException("Module metadata not found: " + resource);
            }
            return load(in);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read module metadata: " + resource, e);
        }
    }

    public ModuleMetadata load(InputStream in) {
        Map<String, Object> root = new Yaml().load(in);
        return fromMap(root);
    }

    public ModuleMetadata loadFromText(String yamlText) {
        Map<String, Object> root = new Yaml().load(yamlText);
        return fromMap(root);
    }

    @SuppressWarnings("unchecked")
    private ModuleMetadata fromMap(Map<String, Object> root) {
        if (root == null) {
            throw new IllegalArgumentException("Empty module metadata");
        }
        Object node = root.get("snail.module");
        if (node == null) {
            Object snail = root.get("snail");
            if (snail instanceof Map<?, ?> snailMap) {
                node = snailMap.get("module");
            }
        }
        if (!(node instanceof Map<?, ?> raw)) {
            throw new IllegalArgumentException("Missing 'snail.module' section in module metadata");
        }
        Map<String, Object> m = (Map<String, Object>) raw;
        return new ModuleMetadata(
                asString(m.get("id")),
                asString(m.get("name")),
                asStringList(m.get("provides")),
                asStringList(m.get("requires")),
                asStringList(m.get("optional-requires")),
                asStringList(m.get("schemas")),
                asString(m.get("migrations")));
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private List<String> asStringList(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof Collection<?> collection) {
            List<String> out = new ArrayList<>(collection.size());
            for (Object item : collection) {
                if (item != null) {
                    out.add(String.valueOf(item));
                }
            }
            return out;
        }
        return List.of(String.valueOf(value));
    }
}
