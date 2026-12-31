package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.SsoSessionRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.iam.api.dto.sso.SessionView;
import com.snail.platform.iam.domain.model.SsoSessionData;
import com.snail.platform.iam.infrastructure.convert.SsoSessionConverter;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.sso.SsoSessionMapper;
import com.snail.platform.iam.infrastructure.persistence.po.sso.SsoSessionPo;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * SSO 会话持久化仓库：封装会话分页、按租户/SID/令牌哈希定位与登录登出写入。
 */
@Repository
public class SsoSessionRepositoryImpl implements SsoSessionRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;
    /** 会话 PO → 摘要视图转换器。 */
    private final SsoSessionConverter sessionConverter;

    /**
     * 创建 SSO 会话仓库。
     *
     * @param persistence IAM 模块持久化入口
     * @param sessionConverter 会话摘要视图转换器
     */
    public SsoSessionRepositoryImpl(IamPersistence persistence, SsoSessionConverter sessionConverter) {
        this.persistence = persistence;
        this.sessionConverter = sessionConverter;
    }

    /**
     * 分页查询当前租户启用状态下会话，按主键倒序。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号过滤，可空
     * @param page 页码
     * @param size 每页大小
     * @return 会话摘要分页结果
     */
    public PageResult<SessionView> pageActive(long tenantId, Long accountId, int page, int size) {
        LambdaQueryWrapper<SsoSessionPo> wrapper = new LambdaQueryWrapper<SsoSessionPo>()
                .eq(SsoSessionPo::getTenantId, tenantId)
                .eq(SsoSessionPo::getStatus, "ACTIVE")
                .eq(accountId != null, SsoSessionPo::getAccountId, accountId)
                .orderByDesc(SsoSessionPo::getId);
        IPage<SsoSessionPo> result = persistence.mapper(SsoSessionMapper.class)
                .selectPage(Page.of(page, size), wrapper);
        List<SessionView> items = result.getRecords().stream().map(sessionConverter::toView).toList();
        return PageResult.of(items, result.getTotal(), page, size);
    }

    /**
     * 按租户、主键与启用状态定位会话。
     *
     * @param tenantId 租户 ID
     * @param id 会话主键
     * @return 会话数据；不存在返回 null
     */
    public SsoSessionData findActiveInTenant(long tenantId, long id) {
        return toData(persistence.mapper(SsoSessionMapper.class).selectOne(new LambdaQueryWrapper<SsoSessionPo>()
                .eq(SsoSessionPo::getTenantId, tenantId)
                .eq(SsoSessionPo::getId, id)
                .eq(SsoSessionPo::getStatus, "ACTIVE")));
    }

    /**
     * 按 SID 定位启用状态会话（跨租户，用于登出定位）。
     *
     * @param sid 会话标识
     * @return 会话数据；不存在返回 null
     */
    public SsoSessionData findActiveBySid(String sid) {
        return toData(persistence.mapper(SsoSessionMapper.class).selectOne(new LambdaQueryWrapper<SsoSessionPo>()
                .eq(SsoSessionPo::getSid, sid)
                .eq(SsoSessionPo::getStatus, "ACTIVE")));
    }

    /**
     * 按 ID Token 哈希定位启用状态会话（用于登出定位）。
     *
     * @param idTokenHash ID Token 哈希
     * @return 会话数据；不存在返回 null
     */
    public SsoSessionData findActiveByIdTokenHash(String idTokenHash) {
        return toData(persistence.mapper(SsoSessionMapper.class).selectOne(new LambdaQueryWrapper<SsoSessionPo>()
                .eq(SsoSessionPo::getIdTokenHash, idTokenHash)
                .eq(SsoSessionPo::getStatus, "ACTIVE")));
    }

    /**
     * 插入 SSO 登录会话并回填主键。
     *
     * @param data 会话数据
     * @return 带主键的会话数据
     */
    public SsoSessionData insert(SsoSessionData data) {
        SsoSessionPo po = toPo(data);
        persistence.mapper(SsoSessionMapper.class).insert(po);
        return toData(po);
    }

    /**
     * 按主键整行更新会话（登出状态、原因、时间等）。
     *
     * @param data 会话数据
     */
    public void update(SsoSessionData data) {
        persistence.mapper(SsoSessionMapper.class).updateById(toPo(data));
    }

    private static SsoSessionData toData(SsoSessionPo po) {
        if (po == null) {
            return null;
        }
        SsoSessionData data = new SsoSessionData();
        data.setId(po.getId());
        data.setTenantId(po.getTenantId());
        data.setAccountId(po.getAccountId());
        data.setSid(po.getSid());
        data.setIssuerCode(po.getIssuerCode());
        data.setClientId(po.getClientId());
        data.setStatus(po.getStatus());
        data.setLogoutReason(po.getLogoutReason());
        data.setLogoutAt(po.getLogoutAt());
        data.setExpiresAt(po.getExpiresAt());
        data.setLoginAt(po.getLoginAt());
        data.setIdTokenHash(po.getIdTokenHash());
        data.setCreateTime(po.getCreateTime());
        data.setCreatorId(po.getCreatorId());
        data.setCreatorName(po.getCreatorName());
        return data;
    }

    private static SsoSessionPo toPo(SsoSessionData data) {
        SsoSessionPo po = new SsoSessionPo();
        po.setId(data.getId());
        po.setTenantId(data.getTenantId());
        po.setAccountId(data.getAccountId());
        po.setSid(data.getSid());
        po.setIssuerCode(data.getIssuerCode());
        po.setClientId(data.getClientId());
        po.setStatus(data.getStatus());
        po.setLogoutReason(data.getLogoutReason());
        po.setLogoutAt(data.getLogoutAt());
        po.setExpiresAt(data.getExpiresAt());
        po.setLoginAt(data.getLoginAt());
        po.setIdTokenHash(data.getIdTokenHash());
        po.setCreateTime(data.getCreateTime());
        po.setCreatorId(data.getCreatorId());
        po.setCreatorName(data.getCreatorName());
        return po;
    }
}
