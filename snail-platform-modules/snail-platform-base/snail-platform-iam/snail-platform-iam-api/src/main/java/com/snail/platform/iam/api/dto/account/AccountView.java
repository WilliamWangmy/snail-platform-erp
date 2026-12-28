package com.snail.platform.iam.api.dto.account;

import com.snail.platform.iam.api.enums.AccountStatus;
import com.snail.platform.iam.api.enums.AccountType;
import java.time.Instant;

/**
 * 账号详情视图；不包含凭据密文与密码相关字段，仅暴露管理员重置所需的凭据乐观锁版本。
 *
 * @param id 账号 ID
 * @param tenantId 租户 ID
 * @param username 登录名，租户内唯一
 * @param displayName 显示名，1-64 字符
 * @param accountType 账号类型
 * @param status 账号状态
 * @param keycloakSub Keycloak 主体标识
 * @param employeeId HRM 员工逻辑引用，可空
 * @param employeeNo HRM 工号快照，可空
 * @param email 邮箱，可空
 * @param locale 展示语言偏好（BCP 47），可空
 * @param timeZone 展示时区偏好，可空
 * @param version 乐观锁版本
 * @param credentialVersion 当前 PASSWORD 凭据的乐观锁版本；尚无凭据时为空
 * @param createTime 创建时间，UTC
 * @param updateTime 最后更新时间，UTC
 */
public record AccountView(
        Long id,
        Long tenantId,
        String username,
        String displayName,
        AccountType accountType,
        AccountStatus status,
        String keycloakSub,
        Long employeeId,
        String employeeNo,
        String email,
        String locale,
        String timeZone,
        Integer version,
        Integer credentialVersion,
        Instant createTime,
        Instant updateTime) {
}
