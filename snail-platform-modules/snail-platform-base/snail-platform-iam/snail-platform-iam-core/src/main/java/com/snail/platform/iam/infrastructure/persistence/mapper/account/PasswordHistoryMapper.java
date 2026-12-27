package com.snail.platform.iam.infrastructure.persistence.mapper.account;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.PasswordHistoryPo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 密码历史数据访问；只追加表，查询仅用于历史防复用比对。
 */
@Mapper
public interface PasswordHistoryMapper extends BaseMapper<PasswordHistoryPo> {

    /**
     * 查询账号最近 N 条密码摘要，按时间倒序（越新越靠前）。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @param limit 返回条数
     * @return 摘要列表，按时间倒序
     */
    java.util.List<String> selectRecentHashes(@Param("tenantId") long tenantId,
                                              @Param("accountId") long accountId,
                                              @Param("limit") int limit);
}
