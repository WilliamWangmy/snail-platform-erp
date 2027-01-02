package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.AccountRepository;
import com.snail.platform.iam.domain.repository.CredentialRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.iam.api.dto.account.AccountQuery;
import com.snail.platform.iam.api.dto.account.AccountView;
import com.snail.platform.iam.domain.model.AccountData;
import com.snail.platform.iam.domain.model.AccountTenantData;
import com.snail.platform.iam.infrastructure.convert.AccountConverter;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountTenantMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountTenantPo;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;

/**
 * 账号持久化仓库：封装账号主档、账号法人归属与凭据版本补充的查询/写入，向业务层返回领域数据与视图。
 */
@Repository
public class AccountRepositoryImpl implements AccountRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;
    /** 账号 PO → 视图转换器。 */
    private final AccountConverter accountConverter;
    /** 凭据版本查询仓库。 */
    private final CredentialRepository credentialRepository;

    /**
     * 创建账号仓库。
     *
     * @param persistence IAM 模块持久化入口
     * @param accountConverter 账号视图转换器
     * @param credentialRepository 凭据仓库（补充凭据版本）
     */
    public AccountRepositoryImpl(IamPersistence persistence, AccountConverter accountConverter,
                             CredentialRepository credentialRepository) {
        this.persistence = persistence;
        this.accountConverter = accountConverter;
        this.credentialRepository = credentialRepository;
    }

    /**
     * 按主键查询未删除账号。
     *
     * @param id 账号 ID
     * @return 账号数据；不存在返回 null
     */
    public AccountData findById(long id) {
        return toData(persistence.mapper(AccountMapper.class).selectById(id));
    }

    /**
     * 按租户与主键查询未删除账号。
     *
     * @param tenantId 租户 ID
     * @param id 账号 ID
     * @return 账号数据；不存在或跨租户返回 null
     */
    public AccountData findInTenant(long tenantId, long id) {
        return toData(persistence.mapper(AccountMapper.class).selectOne(new LambdaQueryWrapper<AccountPo>()
                .eq(AccountPo::getTenantId, tenantId)
                .eq(AccountPo::getId, id)
                .eq(AccountPo::getDeleted, 0)));
    }

    /**
     * 按租户与登录名查询未删除账号。
     *
     * @param tenantId 租户 ID
     * @param username 登录名
     * @return 账号数据；不存在返回 null
     */
    public AccountData findByTenantAndUsername(long tenantId, String username) {
        return toData(persistence.mapper(AccountMapper.class).selectOne(new LambdaQueryWrapper<AccountPo>()
                .eq(AccountPo::getTenantId, tenantId)
                .eq(AccountPo::getUsername, username)
                .eq(AccountPo::getDeleted, 0)));
    }

    /**
     * 按登录名查询全部租户下的账号（仅按 username 等值过滤，逻辑删除仍由框架追加）。
     *
     * @param username 登录名
     * @return 账号数据列表
     */
    public List<AccountData> listByUsername(String username) {
        return persistence.mapper(AccountMapper.class).selectList(new LambdaQueryWrapper<AccountPo>()
                        .eq(AccountPo::getUsername, username)).stream()
                .map(AccountRepositoryImpl::toData).toList();
    }

    /**
     * 按 Keycloak subject 查询账号，按主键升序。
     *
     * @param keycloakSub Keycloak subject
     * @return 账号数据列表
     */
    public List<AccountData> listByKeycloakSub(String keycloakSub) {
        return persistence.mapper(AccountMapper.class).selectList(new LambdaQueryWrapper<AccountPo>()
                        .eq(AccountPo::getKeycloakSub, keycloakSub).orderByAsc(AccountPo::getId)).stream()
                .map(AccountRepositoryImpl::toData).toList();
    }

    /**
     * 判断登录名在租户内是否已存在（未删除账号）。
     *
     * @param tenantId 租户 ID
     * @param username 登录名
     * @return true 表示已存在
     */
    public boolean existsUsername(long tenantId, String username) {
        Long count = persistence.mapper(AccountMapper.class).selectCount(new LambdaQueryWrapper<AccountPo>()
                .eq(AccountPo::getTenantId, tenantId)
                .eq(AccountPo::getUsername, username)
                .eq(AccountPo::getDeleted, 0));
        return count != null && count > 0;
    }

    /**
     * 判断员工映射在租户内是否已存在（未删除账号）。
     *
     * @param tenantId 租户 ID
     * @param employeeId 员工 ID
     * @return true 表示已存在
     */
    public boolean existsEmployee(long tenantId, long employeeId) {
        Long count = persistence.mapper(AccountMapper.class).selectCount(new LambdaQueryWrapper<AccountPo>()
                .eq(AccountPo::getTenantId, tenantId)
                .eq(AccountPo::getEmployeeId, employeeId)
                .eq(AccountPo::getDeleted, 0));
        return count != null && count > 0;
    }

    /**
     * 插入新账号并回填主键。
     *
     * @param data 账号数据
     * @return 带主键的账号数据
     */
    public AccountData insert(AccountData data) {
        AccountPo po = toPo(data);
        persistence.mapper(AccountMapper.class).insert(po);
        return toData(po);
    }

    /**
     * 以期望版本整行更新账号（@Version 乐观锁拦截器自动比对版本），返回是否更新成功。
     *
     * @param data 账号数据
     * @param expectedVersion 期望版本
     * @return true 表示影响 1 行
     */
    public boolean updateOptimistic(AccountData data, int expectedVersion) {
        AccountPo po = toPo(data);
        po.setVersion(expectedVersion);
        return persistence.mapper(AccountMapper.class).updateById(po) == 1;
    }

    /**
     * 乐观锁更新账号基础信息（显示名/语言/时区）。
     *
     * @param tenantId 租户 ID
     * @param id 账号 ID
     * @param version 期望版本
     * @param displayName 显示名
     * @param locale 语言
     * @param timeZone 时区
     * @param updaterId 更新人 ID
     * @param updateTime 更新时间
     * @return 影响行数
     */
    public int updateProfile(long tenantId, long id, int version, String displayName, String locale,
                             String timeZone, Long updaterId, Instant updateTime) {
        return persistence.mapper(AccountMapper.class).updateProfile(tenantId, id, version, displayName, locale,
                timeZone, updaterId, updateTime);
    }

    /**
     * 乐观锁更新账号状态。
     *
     * @param tenantId 租户 ID
     * @param id 账号 ID
     * @param version 期望版本
     * @param status 目标状态
     * @param updaterId 更新人 ID
     * @param updateTime 更新时间
     * @return 影响行数
     */
    public int updateStatus(long tenantId, long id, int version, String status, Long updaterId, Instant updateTime) {
        return persistence.mapper(AccountMapper.class).updateStatus(tenantId, id, version, status, updaterId, updateTime);
    }

    /**
     * 乐观锁回填 Keycloak subject。
     *
     * @param tenantId 租户 ID
     * @param id 账号 ID
     * @param version 期望版本
     * @param keycloakSub Keycloak subject
     * @param updaterId 更新人 ID
     * @param updateTime 更新时间
     * @return 影响行数
     */
    public int updateKeycloakSub(long tenantId, long id, int version, String keycloakSub, Long updaterId,
                                 Instant updateTime) {
        return persistence.mapper(AccountMapper.class).updateKeycloakSub(tenantId, id, version, keycloakSub,
                updaterId, updateTime);
    }

    /**
     * 插入账号法人归属。
     *
     * @param data 账号法人归属数据
     */
    public void insertTenantBinding(AccountTenantData data) {
        AccountTenantPo po = new AccountTenantPo();
        po.setTenantId(data.getTenantId());
        po.setAccountId(data.getAccountId());
        po.setLegalEntityId(data.getLegalEntityId());
        po.setIsPrimary(data.getIsPrimary());
        po.setStatus(data.getStatus());
        persistence.mapper(AccountTenantMapper.class).insert(po);
    }

    /**
     * 查询账号主法人归属 ID；不存在返回 null。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 主法人 ID，可空
     */
    public Long findPrimaryLegalEntityId(long tenantId, long accountId) {
        AccountTenantPo binding = persistence.mapper(AccountTenantMapper.class).selectOne(
                new LambdaQueryWrapper<AccountTenantPo>()
                        .eq(AccountTenantPo::getTenantId, tenantId)
                        .eq(AccountTenantPo::getAccountId, accountId)
                        .eq(AccountTenantPo::getIsPrimary, 1)
                        .eq(AccountTenantPo::getStatus, "ENABLED"));
        return binding == null ? null : binding.getLegalEntityId();
    }

    /**
     * 乐观锁更新主法人绑定行的法人归属（HRM 调动事件联动）。
     *
     * <p>先读主绑定行取当前版本再条件更新；绑定行不存在或版本冲突返回 0，
     * 由服务层转换为 VERSION_CONFLICT 可重试错误。</p>
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @param legalEntityId 目标法人 ID
     * @param updaterId 更新人 ID，可空
     * @param updateTime 更新时间
     * @return 影响行数；0 表示主绑定行不存在或版本冲突
     */
    public int updatePrimaryLegalEntity(long tenantId, long accountId, Long legalEntityId, Long updaterId,
                                        Instant updateTime) {
        AccountTenantPo binding = persistence.mapper(AccountTenantMapper.class).selectOne(
                new LambdaQueryWrapper<AccountTenantPo>()
                        .eq(AccountTenantPo::getTenantId, tenantId)
                        .eq(AccountTenantPo::getAccountId, accountId)
                        .eq(AccountTenantPo::getIsPrimary, 1)
                        .eq(AccountTenantPo::getStatus, "ENABLED"));
        if (binding == null) {
            return 0;
        }
        AccountTenantPo patch = new AccountTenantPo();
        patch.setLegalEntityId(legalEntityId);
        patch.setUpdaterId(updaterId);
        patch.setUpdateTime(updateTime);
        patch.setVersion(binding.getVersion() + 1);
        return persistence.mapper(AccountTenantMapper.class).update(patch,
                new LambdaUpdateWrapper<AccountTenantPo>()
                        .eq(AccountTenantPo::getTenantId, tenantId)
                        .eq(AccountTenantPo::getAccountId, accountId)
                        .eq(AccountTenantPo::getIsPrimary, 1)
                        .eq(AccountTenantPo::getStatus, "ENABLED")
                        .eq(AccountTenantPo::getVersion, binding.getVersion()));
    }

    /**
     * 分页查询账号并批量补充凭据版本。
     *
     * @param tenantId 租户 ID
     * @param query 查询条件
     * @return 账号视图分页结果
     */
    public PageResult<AccountView> page(long tenantId, AccountQuery query) {
        int page = query.pageNum() == null ? 1 : query.pageNum();
        int size = query.pageSize() == null ? 20 : query.pageSize();
        LambdaQueryWrapper<AccountPo> wrapper = new LambdaQueryWrapper<AccountPo>()
                .eq(AccountPo::getTenantId, tenantId)
                .eq(query.status() != null && !query.status().isBlank(), AccountPo::getStatus, query.status())
                .eq(query.accountType() != null && !query.accountType().isBlank(),
                        AccountPo::getAccountType, query.accountType())
                .orderByAsc(AccountPo::getId);
        if (query.keyword() != null && !query.keyword().isBlank()) {
            String kw = query.keyword().trim();
            wrapper.and(w -> w.like(AccountPo::getUsername, kw)
                    .or().like(AccountPo::getDisplayName, kw)
                    .or().like(AccountPo::getEmployeeNo, kw)
                    .or().like(AccountPo::getKeycloakSub, kw));
        }
        IPage<AccountPo> result = persistence.mapper(AccountMapper.class).selectPage(Page.of(page, size), wrapper);
        List<AccountView> items = toViews(tenantId, result.getRecords());
        return PageResult.of(items, result.getTotal(), page, size);
    }

    /**
     * 账号视图补充当前 PASSWORD 凭据版本。
     *
     * @param data 账号数据
     * @return 带凭据版本的账号视图
     */
    public AccountView toView(AccountData data) {
        AccountView view = accountConverter.toView(toPo(data));
        return withCredentialVersion(view,
                credentialRepository.passwordCredentialVersion(data.getTenantId(), data.getId()));
    }

    /**
     * 账号视图（不补充凭据版本，用于开户返回）。
     *
     * @param data 账号数据
     * @return 账号视图
     */
    public AccountView toPlainView(AccountData data) {
        return accountConverter.toView(toPo(data));
    }

    private List<AccountView> toViews(long tenantId, List<AccountPo> accounts) {
        if (accounts.isEmpty()) {
            return List.of();
        }
        List<Long> accountIds = accounts.stream().map(AccountPo::getId).toList();
        Map<Long, Integer> versions = credentialRepository.passwordCredentialVersions(tenantId, accountIds);
        return accounts.stream()
                .map(po -> withCredentialVersion(accountConverter.toView(po), versions.get(po.getId())))
                .toList();
    }

    private static AccountView withCredentialVersion(AccountView view, Integer credentialVersion) {
        return new AccountView(view.id(), view.tenantId(), view.username(), view.displayName(), view.accountType(),
                view.status(), view.keycloakSub(), view.employeeId(), view.employeeNo(), view.email(), view.locale(),
                view.timeZone(), view.version(), credentialVersion, view.createTime(), view.updateTime());
    }

    private static AccountData toData(AccountPo po) {
        if (po == null) {
            return null;
        }
        AccountData data = new AccountData();
        data.setId(po.getId());
        data.setTenantId(po.getTenantId());
        data.setUsername(po.getUsername());
        data.setDisplayName(po.getDisplayName());
        data.setAccountType(po.getAccountType());
        data.setStatus(po.getStatus());
        data.setKeycloakSub(po.getKeycloakSub());
        data.setEmployeeId(po.getEmployeeId());
        data.setEmployeeNo(po.getEmployeeNo());
        data.setEmail(po.getEmail());
        data.setLocale(po.getLocale());
        data.setTimeZone(po.getTimeZone());
        data.setCreatorId(po.getCreatorId());
        data.setCreatorName(po.getCreatorName());
        data.setCreateTime(po.getCreateTime());
        data.setUpdaterId(po.getUpdaterId());
        data.setUpdateTime(po.getUpdateTime());
        data.setDeleted(po.getDeleted());
        data.setVersion(po.getVersion());
        return data;
    }

    private static AccountPo toPo(AccountData data) {
        AccountPo po = new AccountPo();
        po.setId(data.getId());
        po.setTenantId(data.getTenantId());
        po.setUsername(data.getUsername());
        po.setDisplayName(data.getDisplayName());
        po.setAccountType(data.getAccountType());
        po.setStatus(data.getStatus());
        po.setKeycloakSub(data.getKeycloakSub());
        po.setEmployeeId(data.getEmployeeId());
        po.setEmployeeNo(data.getEmployeeNo());
        po.setEmail(data.getEmail());
        po.setLocale(data.getLocale());
        po.setTimeZone(data.getTimeZone());
        po.setCreatorId(data.getCreatorId());
        po.setCreatorName(data.getCreatorName());
        po.setCreateTime(data.getCreateTime());
        po.setUpdaterId(data.getUpdaterId());
        po.setUpdateTime(data.getUpdateTime());
        po.setDeleted(data.getDeleted());
        po.setVersion(data.getVersion());
        return po;
    }
}
