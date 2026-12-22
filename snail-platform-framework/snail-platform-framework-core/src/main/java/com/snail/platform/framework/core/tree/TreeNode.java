package com.snail.platform.framework.core.tree;

import java.util.List;

/**
 * 通用树节点接口。
 *
 * <p>节点需要提供自身 ID、父节点 ID 与子节点列表；使用 {@link TreeUtils#build(java.util.Collection)} 时，
 * children() 必须返回可写的非空列表，以便工具构建层级关系。</p>
 *
 * @param <ID> 节点 ID 类型
 * @param <T> 节点自身类型
 */
public interface TreeNode<ID, T extends TreeNode<ID, T>> {

    /**
     * 获取节点 ID。
     *
     * @return 节点 ID
     */
    ID id();

    /**
     * 获取父节点 ID。
     *
     * @return 父节点 ID，根节点为 null
     */
    ID parentId();

    /**
     * 获取子节点列表。
     *
     * @return 可写的子节点列表
     */
    List<T> children();
}
