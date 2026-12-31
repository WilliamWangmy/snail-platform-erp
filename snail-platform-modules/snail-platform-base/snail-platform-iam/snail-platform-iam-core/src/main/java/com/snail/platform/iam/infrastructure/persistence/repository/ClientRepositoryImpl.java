package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.ClientRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.iam.domain.model.ClientData;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.sso.ClientMapper;
import com.snail.platform.iam.infrastructure.persistence.po.sso.ClientPo;
import org.springframework.stereotype.Repository;

/**
 * OAuth 客户端注册持久化仓库：按 clientId 查询启用客户端并解析地址白名单。
 */
@Repository
public class ClientRepositoryImpl implements ClientRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;

    /**
     * 创建客户端仓库。
     *
     * @param persistence IAM 模块持久化入口
     */
    public ClientRepositoryImpl(IamPersistence persistence) {
        this.persistence = persistence;
    }

    /**
     * 按 clientId 查询启用状态客户端，并将回调/登出白名单 JSON 解析为只读列表。
     *
     * @param clientId 客户端标识
     * @return 客户端数据；不存在返回 null
     */
    public ClientData findEnabled(String clientId) {
        ClientPo po = persistence.mapper(ClientMapper.class).selectOne(new LambdaQueryWrapper<ClientPo>()
                .eq(ClientPo::getClientId, clientId)
                .eq(ClientPo::getStatus, "ENABLED"));
        if (po == null) {
            return null;
        }
        ClientData data = new ClientData();
        data.setId(po.getId());
        data.setClientId(po.getClientId());
        data.setIssuerCode(po.getIssuerCode());
        data.setName(po.getName());
        data.setStatus(po.getStatus());
        data.setRedirectUris(po.getRedirectUris());
        data.setPostLogoutRedirectUris(po.getPostLogoutRedirectUris());
        return data;
    }

    /**
     * 查询任意启用且配置了登出跳转白名单的客户端（登出流程定位回调客户端使用）。
     *
     * @return 客户端数据；不存在返回 null
     */
    public ClientData findEnabledForLogout() {
        ClientPo po = persistence.mapper(ClientMapper.class).selectOne(new LambdaQueryWrapper<ClientPo>()
                .eq(ClientPo::getStatus, "ENABLED")
                .likeRight(ClientPo::getPostLogoutRedirectUris, "["));
        if (po == null) {
            return null;
        }
        ClientData data = new ClientData();
        data.setId(po.getId());
        data.setClientId(po.getClientId());
        data.setIssuerCode(po.getIssuerCode());
        data.setName(po.getName());
        data.setStatus(po.getStatus());
        data.setRedirectUris(po.getRedirectUris());
        data.setPostLogoutRedirectUris(po.getPostLogoutRedirectUris());
        return data;
    }
}
