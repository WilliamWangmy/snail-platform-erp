package com.snail.platform.iam.infrastructure.persistence.mapper.account;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import java.time.Instant;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 账号主档数据访问；通用 CRUD 走 BaseMapper，更新走乐观锁 XML 方法。
 */
@Mapper
public interface AccountMapper extends BaseMapper<AccountPo> {

    /**
     * 乐观锁更新账号基础信息（显示名/语言/时区）。
     *
     * @param tenantId 租户 ID
     * @param id 账号 ID
     * @param version 期望版本
     * @param displayName 显示名
     * @param locale 语言偏好，可空
     * @param timeZone 时区偏好，可空
     * @param updaterId 更新人
     * @param updateTime 更新时间
     * @return 影响行数；0 表示版本冲突
     */
    int updateProfile(@Param("tenantId") long tenantId, @Param("id") long id, @Param("version") int version,
                      @Param("displayName") String displayName, @Param("locale") String locale,
                      @Param("timeZone") String timeZone, @Param("updaterId") Long updaterId,
                      @Param("updateTime") Instant updateTime);

    /**
     * 乐观锁更新账号状态（启停用/解锁/激活）。
     *
     * @param tenantId 租户 ID
     * @param id 账号 ID
     * @param version 期望版本
     * @param status 目标状态
     * @param updaterId 更新人
     * @param updateTime 更新时间
     * @return 影响行数；0 表示版本冲突
     */
    int updateStatus(@Param("tenantId") long tenantId, @Param("id") long id, @Param("version") int version,
                     @Param("status") String status, @Param("updaterId") Long updaterId,
                     @Param("updateTime") Instant updateTime);

    /**
     * 首次登录对账时回写 keycloak_sub。
     *
     * @param tenantId 租户 ID
     * @param id 账号 ID
     * @param version 期望版本
     * @param keycloakSub Keycloak 主体标识
     * @param updaterId 更新人
     * @param updateTime 更新时间
     * @return 影响行数；0 表示版本冲突
     */
    int updateKeycloakSub(@Param("tenantId") long tenantId, @Param("id") long id, @Param("version") int version,
                          @Param("keycloakSub") String keycloakSub, @Param("updaterId") Long updaterId,
                          @Param("updateTime") Instant updateTime);
}
