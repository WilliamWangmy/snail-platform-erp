package com.snail.platform.framework.bootstrap.module;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 启动前依赖闭包校验：强依赖缺失时启动失败，弱依赖缺失时降级告警，并检测循环依赖。
 *
 * <p>循环依赖按边强度区分：仅含强依赖边的环视为装配错误（阻塞启动）；
 * 含弱依赖（optional-requires）边的环视为设计告警（模块互为增强是合法形态），
 * 记录到 {@link Result#weakDependencyCycles()} 由报告输出 WARN，不阻塞启动。</p>
 */
public final class DependencyClosureValidator {

    /**
     * 依赖闭包校验结果。
     *
     * @param missingStrongDependencies 强依赖缺失条目
     * @param missingOptionalDependencies 弱依赖缺失条目
     * @param dependencyCycles 循环依赖路径列表（含强依赖边的环，阻塞启动）
     * @param weakDependencyCycles 弱依赖环路径列表（纯弱依赖边构成的环，仅告警）
     */
    public record Result(
            List<String> missingStrongDependencies,
            List<String> missingOptionalDependencies,
            List<String> dependencyCycles,
            List<String> weakDependencyCycles) {

        /**
         * 兼容三参构造，默认无弱依赖环。
         *
         * @param missingStrongDependencies 强依赖缺失条目
         * @param missingOptionalDependencies 弱依赖缺失条目
         * @param dependencyCycles 循环依赖路径列表
         */
        public Result(List<String> missingStrongDependencies, List<String> missingOptionalDependencies,
                List<String> dependencyCycles) {
            this(missingStrongDependencies, missingOptionalDependencies, dependencyCycles, List.of());
        }

        /** 规范化结果列表为不可变集合。 */
        public Result {
            missingStrongDependencies = missingStrongDependencies == null ? List.of() : List.copyOf(missingStrongDependencies);
            missingOptionalDependencies = missingOptionalDependencies == null ? List.of() : List.copyOf(missingOptionalDependencies);
            dependencyCycles = dependencyCycles == null ? List.of() : List.copyOf(dependencyCycles);
            weakDependencyCycles = weakDependencyCycles == null ? List.of() : List.copyOf(weakDependencyCycles);
        }

        /**
         * 判断闭包是否有效。
         *
         * @return 无强依赖缺失且无循环依赖时返回 true
         */
        public boolean valid() {
            return missingStrongDependencies.isEmpty() && dependencyCycles.isEmpty();
        }
    }

    /**
     * 校验启用模块的依赖闭包与循环依赖。
     *
     * @param enabledModules 启用模块列表
     * @return 校验结果
     */
    public Result validate(Collection<ModuleMetadata> enabledModules) {
        List<ModuleMetadata> modules = enabledModules == null ? List.of() : new ArrayList<>(enabledModules);
        Set<String> enabledIds = new HashSet<>();
        // 收集启用模块 id
        for (ModuleMetadata module : modules) {
            if (module.id() != null) {
                enabledIds.add(module.id());
            }
        }
        List<String> missingStrong = new ArrayList<>();
        List<String> missingOptional = new ArrayList<>();
        Map<String, ModuleMetadata> moduleMap = new LinkedHashMap<>();
        // 按启用顺序校验强/弱依赖并建立依赖图索引
        for (ModuleMetadata module : modules) {
            if (module.id() == null) {
                continue;
            }
            moduleMap.put(module.id(), module);
            module.requires().stream()
                    .filter(Objects::nonNull)
                    .filter(dep -> !enabledIds.contains(dep))
                    .forEach(dep -> missingStrong.add(module.id() + " -> " + dep));
            module.optionalRequires().stream()
                    .filter(Objects::nonNull)
                    .filter(dep -> !enabledIds.contains(dep))
                    .forEach(dep -> missingOptional.add(module.id() + " -> " + dep));
        }
        // 强依赖图与全量依赖图分别检测环：强环阻塞启动，弱环降级为告警
        Map<String, Set<String>> strongGraph = buildGraph(moduleMap, false);
        Map<String, Set<String>> fullGraph = buildGraph(moduleMap, true);
        List<String> strongCycles = findCycles(moduleMap.keySet(), strongGraph);
        List<String> allCycles = findCycles(moduleMap.keySet(), fullGraph);
        // 全量图中剔除强环后剩下的即纯弱依赖环
        Set<String> strongCycleSet = new LinkedHashSet<>(strongCycles);
        List<String> weakCycles = new ArrayList<>();
        for (String cycle : allCycles) {
            if (!strongCycleSet.contains(cycle)) {
                weakCycles.add(cycle);
            }
        }
        return new Result(missingStrong, missingOptional, strongCycles, weakCycles);
    }

    /**
     * 构建启用模块依赖图。
     *
     * @param moduleMap 模块 id 到元数据映射
     * @param includeOptional 是否纳入弱依赖边（false 仅强依赖，true 强依赖加已启用的弱依赖）
     * @return 邻接表
     */
    private Map<String, Set<String>> buildGraph(Map<String, ModuleMetadata> moduleMap, boolean includeOptional) {
        Map<String, Set<String>> graph = new LinkedHashMap<>();
        for (Map.Entry<String, ModuleMetadata> entry : moduleMap.entrySet()) {
            Set<String> edges = new LinkedHashSet<>();
            // 强依赖始终视为启动期依赖边；弱依赖仅在 includeOptional 时纳入
            addEnabledDependencies(edges, entry.getValue().requires(), moduleMap);
            if (includeOptional) {
                addEnabledDependencies(edges, entry.getValue().optionalRequires(), moduleMap);
            }
            graph.put(entry.getKey(), edges);
        }
        return graph;
    }

    /**
     * 收集模块中已启用的依赖 id。
     *
     * @param edges 邻居集合
     * @param dependencies 依赖 id 列表
     * @param moduleMap 启用模块索引
     */
    private void addEnabledDependencies(
            Set<String> edges,
            List<String> dependencies,
            Map<String, ModuleMetadata> moduleMap) {
        for (String dependency : dependencies) {
            if (dependency != null && moduleMap.containsKey(dependency)) {
                edges.add(dependency);
            }
        }
    }

    /**
     * 深度优先检测依赖环并返回环路径。
     *
     * @param orderedIds 启用模块 id 顺序
     * @param graph 邻接表
     * @return 环路径列表
     */
    private List<String> findCycles(Collection<String> orderedIds, Map<String, Set<String>> graph) {
        Map<String, Integer> state = new HashMap<>();
        List<String> stack = new ArrayList<>();
        Set<String> cycles = new LinkedHashSet<>();
        for (String id : orderedIds) {
            if (state.getOrDefault(id, 0) == 0) {
                dfs(id, graph, state, stack, cycles);
            }
        }
        return new ArrayList<>(cycles);
    }

    /**
     * 深度优先遍历单个节点。
     *
     * @param current 当前节点
     * @param graph 邻接表
     * @param state 访问状态：0 未访问、1 访问中、2 已完成
     * @param stack 当前递归路径
     * @param cycles 发现的环路径集合
     */
    private void dfs(
            String current,
            Map<String, Set<String>> graph,
            Map<String, Integer> state,
            List<String> stack,
            Set<String> cycles) {
        // 标记为访问中并入栈
        state.put(current, 1);
        stack.add(current);
        for (String next : graph.getOrDefault(current, Set.of())) {
            int nextState = state.getOrDefault(next, 0);
            if (nextState == 0) {
                // 继续深度优先
                dfs(next, graph, state, stack, cycles);
            } else if (nextState == 1) {
                // 遇到访问中的节点，记录环路径
                int start = stack.indexOf(next);
                if (start >= 0) {
                    List<String> cycle = new ArrayList<>(stack.subList(start, stack.size()));
                    cycle.add(next);
                    cycles.add(String.join(" -> ", cycle));
                }
            }
        }
        // 回溯：移出当前路径并标记完成
        stack.remove(stack.size() - 1);
        state.put(current, 2);
    }
}
