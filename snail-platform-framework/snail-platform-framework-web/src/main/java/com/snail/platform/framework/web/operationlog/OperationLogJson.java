package com.snail.platform.framework.web.operationlog;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.JsonNodeType;
import tools.jackson.databind.node.ObjectNode;

/**
 * 操作日志 JSON 工具：参数转 JSON 树并按字段名掩码。
 *
 * <p>使用框架统一 Jackson 3（tools.jackson）；序列化失败仅输出固定占位符，绝不泄露原始对象文本。</p>
 */
final class OperationLogJson {

    /** 掩码占位。 */
    private static final String MASK = "***";

    /** 共享只读 ObjectMapper；Jackson 3 实例线程安全。 */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 工具类禁止实例化。 */
    private OperationLogJson() {
    }

    /**
     * 序列化单参并掩码；失败时返回固定占位符，避免 toString 中的敏感信息绕过掩码。
     *
     * @param arg 参数值
     * @param masked 掩码字段名集合（不区分大小写 contains 命中）
     * @return JSON 字符串
     */
    static String maskedJson(Object arg, Set<String> masked) {
        if (arg == null) {
            return "null";
        }
        try {
            JsonNode tree = MAPPER.valueToTree(arg);
            mask(tree, masked);
            return MAPPER.writeValueAsString(tree);
        } catch (Exception degraded) {
            return "\"***\"";
        }
    }

    /**
     * 递归掩码：对象字段名命中掩码集合即替换为 ***，数组与其他节点继续下钻。
     *
     * @param node JSON 节点
     * @param masked 掩码字段名集合
     */
    private static void mask(JsonNode node, Set<String> masked) {
        if (node == null) {
            return;
        }
        if (node.getNodeType() == JsonNodeType.ARRAY) {
            for (int i = 0; i < node.size(); i++) {
                mask(node.get(i), masked);
            }
            return;
        }
        if (node.getNodeType() != JsonNodeType.OBJECT) {
            return;
        }
        ObjectNode object = (ObjectNode) node;
        // 先取字段名快照再改写，避免遍历中途变更结构（Jackson 3 API：propertyNames）
        List<String> names = new ArrayList<>(object.propertyNames());
        for (String name : names) {
            if (matches(name, masked)) {
                object.put(name, MASK);
            } else {
                mask(object.get(name), masked);
            }
        }
    }

    /**
     * 判断字段名是否命中掩码集合：不区分大小写的包含匹配。
     *
     * @param name 字段名
     * @param masked 掩码字段名集合
     * @return true 表示命中
     */
    private static boolean matches(String name, Set<String> masked) {
        String lower = name.toLowerCase();
        for (String key : masked) {
            if (lower.contains(key.toLowerCase())) {
                return true;
            }
        }
        return false;
    }

}
