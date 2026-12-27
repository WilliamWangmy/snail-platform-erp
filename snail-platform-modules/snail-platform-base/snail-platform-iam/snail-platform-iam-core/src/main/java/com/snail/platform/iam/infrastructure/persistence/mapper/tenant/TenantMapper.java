package com.snail.platform.iam.infrastructure.persistence.mapper.tenant;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.tenant.TenantPo;
import java.time.Instant;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 租户数据访问；通用查询走 BaseMapper，登录策略变更走乐观锁 XML 方法。
 */
@Mapper
public interface TenantMapper extends BaseMapper<TenantPo> {

    /**
     * 乐观锁更新租户本地登录开关。
     *
     * @param id 租户 ID
     * @param version 期望版本
     * @param localLoginEnabled 目标开关值：1=允许，0=禁止
     * @param updaterId 更新人 ID
     * @param updateTime 更新时间
     * @return 影响行数；0 表示版本冲突或租户不存在
     */
    int updateLoginPolicy(@Param("id") long id, @Param("version") int version,
                          @Param("localLoginEnabled") int localLoginEnabled,
                          @Param("updaterId") Long updaterId, @Param("updateTime") Instant updateTime);
}
