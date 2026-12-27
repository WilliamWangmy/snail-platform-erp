package com.snail.platform.iam.api.dto.account;

import com.snail.platform.framework.core.query.PageQuery;

/**
 * 账号分页查询条件；关键字命中登录名、显示名、员工号或 keycloak_sub。
 *
 * @param status 状态过滤，可空
 * @param accountType 类型过滤，可空
 * @param keyword 关键字，可空
 * @param pageNum 页码，从 1 开始
 * @param pageSize 每页条数
 */
public record AccountQuery(String status, String accountType, String keyword,
                           Integer pageNum, Integer pageSize) implements PageQuery {
}
