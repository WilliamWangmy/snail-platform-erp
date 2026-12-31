package com.snail.platform.iam.domain.repository;

import com.snail.platform.iam.api.dto.sso.SsoProviderView;
import java.util.List;

/**
 * SsoProviderRepository 领域仓库端口（实现位于基础设施持久层）。
 * SSO 身份提供方持久化仓库：封装提供方列表与按编码查询并映射为只读视图。
 */
public interface SsoProviderRepository {

    public List<SsoProviderView> listAll();

    public SsoProviderView findByCode(String code);

}
