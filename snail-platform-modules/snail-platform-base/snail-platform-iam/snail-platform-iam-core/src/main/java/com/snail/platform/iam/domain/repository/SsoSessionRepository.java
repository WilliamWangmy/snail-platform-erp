package com.snail.platform.iam.domain.repository;

import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.iam.api.dto.sso.SessionView;
import com.snail.platform.iam.domain.model.SsoSessionData;
import java.util.List;

/**
 * SsoSessionRepository 领域仓库端口（实现位于基础设施持久层）。
 * SSO 会话持久化仓库：封装会话分页、按租户/SID/令牌哈希定位与登录登出写入。
 */
public interface SsoSessionRepository {

    public PageResult<SessionView> pageActive(long tenantId, Long accountId, int page, int size);

    public SsoSessionData findActiveInTenant(long tenantId, long id);

    public SsoSessionData findActiveBySid(String sid);

    public SsoSessionData findActiveByIdTokenHash(String idTokenHash);

    public SsoSessionData insert(SsoSessionData data);

    public void update(SsoSessionData data);

}
