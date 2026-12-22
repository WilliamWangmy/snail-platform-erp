package com.snail.platform.framework.core.tree;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * 通用树结构构建与遍历工具。
 */
public final class TreeUtils {

    private TreeUtils() {
    }

    /**
     * 使用自定义取值函数将扁平列表构建为树。
     *
     * @param nodes 扁平节点集合
     * @param idGetter 节点 ID 提取函数
     * @param parentIdGetter 父节点 ID 提取函数
     * @param childrenSetter 子节点列表回填函数
     * @param <ID> 节点 ID 类型
     * @param <T> 节点类型
     * @return 根节点列表，保持输入顺序
     */
    public static <ID, T> List<T> build(
            Collection<T> nodes,
            Function<T, ID> idGetter,
            Function<T, ID> parentIdGetter,
            BiConsumer<T, List<T>> childrenSetter) {
        // 空输入直接返回空列表
        if (nodes == null || nodes.isEmpty()) {
            return List.of();
        }
        Map<ID, T> nodeMap = new LinkedHashMap<>();
        Map<ID, List<T>> childrenMap = new LinkedHashMap<>();
        // 第一遍：建立 ID 索引并校验重复 ID
        for (T node : nodes) {
            ID id = idGetter.apply(node);
            if (nodeMap.putIfAbsent(id, node) != null) {
                throw new IllegalArgumentException("duplicate tree node id: " + id);
            }
        }
        List<T> roots = new ArrayList<>();
        // 第二遍：按父节点挂载，父节点不存在的节点视为根节点
        for (T node : nodes) {
            ID id = idGetter.apply(node);
            ID parentId = parentIdGetter.apply(node);
            if (parentId == null || !nodeMap.containsKey(parentId)) {
                roots.add(node);
            } else if (parentId.equals(id)) {
                // 自引用节点按根节点处理，避免死循环
                roots.add(node);
            } else {
                childrenMap.computeIfAbsent(parentId, key -> new ArrayList<>()).add(node);
            }
        }
        // 第三遍：递归回填子节点，同时检测环
        Set<ID> visited = new HashSet<>();
        for (T root : roots) {
            ID rootId = idGetter.apply(root);
            // 标记根节点已访问，用于最后发现未挂到树上的环
            visited.add(rootId);
            childrenSetter.accept(root,
                    buildChildren(rootId, childrenMap, idGetter, childrenSetter, new HashSet<>(), visited));
        }
        // 仍有节点未被访问说明存在无法从根节点到达的环
        if (visited.size() < nodeMap.size()) {
            throw new IllegalArgumentException("tree cycle detected");
        }
        return roots;
    }

    /**
     * 使用 {@link TreeNode} 接口构建树。
     *
     * @param nodes 扁平节点集合
     * @param <ID> 节点 ID 类型
     * @param <T> 节点类型
     * @return 根节点列表
     */
    public static <ID, T extends TreeNode<ID, T>> List<T> build(Collection<T> nodes) {
        return build(
                nodes,
                TreeNode::id,
                TreeNode::parentId,
                (node, children) -> {
                    // 使用节点提供的可写子列表回填
                    node.children().clear();
                    node.children().addAll(children);
                });
    }

    /**
     * 递归构建某节点的子节点列表。
     *
     * @param id 当前节点 ID
     * @param childrenMap 父 ID 到子节点列表的映射
     * @param idGetter 节点 ID 提取函数
     * @param childrenSetter 子节点回填函数
     * @param ancestors 当前递归路径，用于环检测
     * @param <ID> 节点 ID 类型
     * @param <T> 节点类型
     * @return 子节点列表
     */
    private static <ID, T> List<T> buildChildren(
            ID id,
            Map<ID, List<T>> childrenMap,
            Function<T, ID> idGetter,
            BiConsumer<T, List<T>> childrenSetter,
            Set<ID> ancestors,
            Set<ID> visited) {
        // 发现环时直接失败，避免无限递归
        if (!ancestors.add(id)) {
            throw new IllegalArgumentException("tree cycle detected at node: " + id);
        }
        List<T> children = childrenMap.get(id);
        if (children == null || children.isEmpty()) {
            // 清理环检测路径后返回空列表
            ancestors.remove(id);
            return List.of();
        }
        List<T> result = new ArrayList<>(children.size());
        for (T child : children) {
            ID childId = idGetter.apply(child);
            // 记录已访问节点，供整体环检测使用
            visited.add(childId);
            List<T> grandchildren = buildChildren(childId, childrenMap, idGetter, childrenSetter, ancestors, visited);
            childrenSetter.accept(child, grandchildren);
            result.add(child);
        }
        ancestors.remove(id);
        return result;
    }

    /**
     * 深度优先遍历树并返回扁平列表。
     *
     * @param roots 根节点集合
     * @param childrenGetter 子节点提取函数
     * @param <T> 节点类型
     * @return 深度优先顺序的扁平列表
     */
    public static <T> List<T> flatten(Collection<T> roots, Function<T, List<T>> childrenGetter) {
        if (roots == null || roots.isEmpty()) {
            return Collections.emptyList();
        }
        List<T> result = new ArrayList<>();
        // 逐个根节点做前序遍历
        for (T root : roots) {
            flattenNode(root, childrenGetter, result);
        }
        return result;
    }

    /**
     * 递归前序展开单个节点。
     *
     * @param node 当前节点
     * @param childrenGetter 子节点提取函数
     * @param result 结果收集列表
     * @param <T> 节点类型
     */
    private static <T> void flattenNode(T node, Function<T, List<T>> childrenGetter, List<T> result) {
        // 先收集当前节点
        result.add(node);
        List<T> children = childrenGetter.apply(node);
        if (children == null || children.isEmpty()) {
            return;
        }
        // 再递归收集子节点
        for (T child : children) {
            flattenNode(child, childrenGetter, result);
        }
    }
}
