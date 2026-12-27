package com.snail.platform.iam.api.facade;

import java.util.List;
import java.util.Optional;

/**
 * IAM 跨模块只读 Facade 契约；其他业务模块只允许依赖本接口，禁止访问 iam-core 内部实现。
 *
 * <p>实现方（iam-core）必须快速返回并自带缓存兜底策略；查询失败由调用方按失败关闭处理。</p>
 */
public interface IamFacade {

    /**
     * 查询账号在指定租户内被授权的全部权限码（去重升序）。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 生效权限码集合，无授权时为空列表
     */
    List<String> listGrantedPermissionCodes(long tenantId, long accountId);

    /**
     * 按登录名查询账号摘要（租户内）。
     *
     * @param tenantId 租户 ID
     * @param username 登录名
     * @return 账号 ID 与显示名；不存在时为空
     */
    Optional<AccountSummary> findAccountByUsername(long tenantId, String username);

    /**
     * 账号摘要。
     *
     * @param accountId 账号 ID
     * @param username 登录名
     * @param displayName 显示名
     * @param status 账号状态编码
     */
    record AccountSummary(long accountId, String username, String displayName, String status) {
    }
}
