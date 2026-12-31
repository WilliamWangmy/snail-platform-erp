package com.snail.platform.iam.domain.repository;

import com.snail.platform.iam.domain.model.ClientData;

/**
 * ClientRepository 领域仓库端口（实现位于基础设施持久层）。
 * OAuth 客户端注册持久化仓库：按 clientId 查询启用客户端并解析地址白名单。
 */
public interface ClientRepository {

    public ClientData findEnabled(String clientId);

    public ClientData findEnabledForLogout();

}
