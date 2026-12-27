package com.snail.platform.iam.infrastructure.convert;

import com.snail.platform.iam.api.dto.sso.SessionView;
import com.snail.platform.iam.infrastructure.persistence.po.sso.SsoSessionPo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;

/**
 * SSO 会话 PO → 摘要视图映射器（不含 reason/logout 审计字段，仅供查询展示）。
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface SsoSessionConverter {

    /**
     * 会话转摘要视图。
     *
     * @param po 会话 PO
     * @return 会话摘要视图
     */
    SessionView toView(SsoSessionPo po);
}
