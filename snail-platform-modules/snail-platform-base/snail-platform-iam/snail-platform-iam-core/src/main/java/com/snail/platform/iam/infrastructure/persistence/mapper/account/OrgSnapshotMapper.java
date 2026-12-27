package com.snail.platform.iam.infrastructure.persistence.mapper.account;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.OrgSnapshotPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 组织快照数据访问；由 HRM organization.* 事件驱动维护（P0 收窄版）。
 */
@Mapper
public interface OrgSnapshotMapper extends BaseMapper<OrgSnapshotPo> {
}
