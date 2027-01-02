package com.snail.platform.iam.infrastructure.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.EventPermanentException;
import com.snail.platform.framework.event.EventScope;
import com.snail.platform.iam.api.dto.account.AccountUpdateRequest;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.application.account.AccountApplicationService;
import com.snail.platform.iam.infrastructure.auth.AccountTokenRevocationStore;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.config.IamTransactions;
import com.snail.platform.iam.domain.repository.AccountRepository;
import com.snail.platform.iam.infrastructure.event.HrmOffboardedAccountFreezer.Payload;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountPo;
import com.snail.platform.iam.infrastructure.keycloak.KeycloakAdminClient;
import com.snail.platform.iam.infrastructure.event.IamEventPublisher;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.ObjectProvider;

/**
 * HRM 员工生命周期事件消费者（离职冻结/再入职恢复/调动同步/资料同步）单测。
 *
 * <p>应用服务与事件支撑均为 Mockito 桩，仅验证消费编排逻辑：
 * 载荷契约校验、状态/归属幂等跳过与联动调用。</p>
 */
class HrmLifecycleEventConsumerTest {

    /** 测试租户 ID。 */
    private static final long TENANT = 10L;

    private HrmLifecycleAccountSupport support;
    private AccountApplicationService accounts;
    private HrmOffboardedAccountFreezer freezer;
    private HrmRehiredAccountRestorer restorer;
    private HrmTransferredAccountUpdater transferred;
    private HrmEmployeeProfileSyncer profileSyncer;

    @BeforeEach
    void setUp() {
        support = Mockito.mock(HrmLifecycleAccountSupport.class);
        accounts = Mockito.mock(AccountApplicationService.class);
        freezer = new HrmOffboardedAccountFreezer(support, accounts);
        restorer = new HrmRehiredAccountRestorer(support, accounts);
        transferred = new HrmTransferredAccountUpdater(support, accounts);
        profileSyncer = new HrmEmployeeProfileSyncer(support);
    }

    private AccountPo account(long id, String status, int version) {
        AccountPo po = new AccountPo();
        po.setId(id);
        po.setTenantId(TENANT);
        po.setStatus(status);
        po.setVersion(version);
        po.setDisplayName("旧名");
        return po;
    }

    private <T> EventEnvelope<T> envelope(String eventType, T payload) {
        return new EventEnvelope<>(UUID.randomUUID().toString(), eventType, 1,
                Instant.now(), EventScope.TENANT, TENANT, null, null, "employee-1", payload);
    }

    private Payload payload(Long employeeId, String employeeNo) {
        return new Payload(employeeId, employeeNo, "张三");
    }

    private HrmRehiredAccountRestorer.Payload rehirePayload(Long employeeId, String employeeNo) {
        return new HrmRehiredAccountRestorer.Payload(employeeId, employeeNo, "张三");
    }

    /* ---- 离职冻结 ---- */

    @Test
    void freezerShouldDisableActiveAccountOnOffboarded() {
        AccountPo po = account(1001L, "ACTIVE", 3);
        when(support.findAccountByEmployeeId(TENANT, 7L)).thenReturn(po);

        freezer.onEvent(envelope("snail.hrm.employee.offboarded.v1", payload(7L, "EMP1001")));

        verify(accounts).disable(1001L, 3);
    }

    @Test
    void freezerShouldSkipAlreadyDisabledAccount() {
        when(support.findAccountByEmployeeId(TENANT, 7L)).thenReturn(account(1001L, "DISABLED", 3));

        freezer.onEvent(envelope("snail.hrm.employee.offboarded.v1", payload(7L, "EMP1001")));

        verify(accounts, never()).disable(anyLong(), any());
    }

    @Test
    void freezerShouldSkipWhenNoMappedAccount() {
        when(support.findAccountByEmployeeId(TENANT, 7L)).thenReturn(null);

        freezer.onEvent(envelope("snail.hrm.employee.offboarded.v1", payload(7L, "EMP1001")));

        verify(accounts, never()).disable(anyLong(), any());
    }

    @Test
    void freezerShouldRejectPayloadMissingEmployeeIdentity() {
        assertThatThrownBy(() -> freezer.onEvent(
                envelope("snail.hrm.employee.offboarded.v1", payload(null, "EMP1001"))))
                .isInstanceOf(EventPermanentException.class);
        assertThatThrownBy(() -> freezer.onEvent(
                envelope("snail.hrm.employee.offboarded.v1", payload(7L, ""))))
                .isInstanceOf(EventPermanentException.class);
    }

    /* ---- 再入职恢复 ---- */

    @Test
    void restorerShouldEnableDisabledAccountAndSyncName() {
        AccountPo po = account(1001L, "DISABLED", 3);
        when(support.findAccountByEmployeeId(TENANT, 7L)).thenReturn(po);

        restorer.onEvent(envelope("snail.hrm.employee.rehired.v1", rehirePayload(7L, "EMP1001")));

        verify(accounts).enable(1001L, 3);
        verify(support).syncDisplayName(TENANT, 1001L, "张三");
    }

    @Test
    void restorerShouldOnlySyncNameWhenNotDisabled() {
        AccountPo po = account(1001L, "ACTIVE", 5);
        when(support.findAccountByEmployeeId(TENANT, 7L)).thenReturn(po);

        restorer.onEvent(envelope("snail.hrm.employee.rehired.v1", rehirePayload(7L, "EMP1001")));

        verify(accounts, never()).enable(anyLong(), any());
        verify(support).syncDisplayName(TENANT, 1001L, "张三");
    }

    /* ---- 调动同步 ---- */

    @Test
    void transferredShouldSyncLegalEntityAndName() {
        AccountPo po = account(1001L, "ACTIVE", 3);
        when(support.findAccountByEmployeeId(TENANT, 7L)).thenReturn(po);

        HrmTransferredAccountUpdater.Payload payload =
                new HrmTransferredAccountUpdater.Payload(7L, "EMP1001", "张三", 66L);
        transferred.onEvent(envelope("snail.hrm.employee.transferred.v1", payload));

        verify(accounts).syncLegalEntity(1001L, 66L);
        verify(support).syncDisplayName(TENANT, 1001L, "张三");
    }

    @Test
    void transferredShouldRejectPayloadMissingEmployeeIdentity() {
        assertThatThrownBy(() -> transferred.onEvent(envelope(
                "snail.hrm.employee.transferred.v1", new HrmTransferredAccountUpdater.Payload(
                        null, "EMP1001", "张三", 66L))))
                .isInstanceOf(EventPermanentException.class);
    }

    /* ---- 资料同步 ---- */

    @Test
    void profileSyncerShouldSyncDisplayName() {
        AccountPo po = account(1001L, "ACTIVE", 3);
        when(support.findAccountByEmployeeId(TENANT, 7L)).thenReturn(po);

        profileSyncer.onEvent(envelope("snail.hrm.employee.updated.v1",
                new HrmEmployeeProfileSyncer.Payload(7L, "EMP1001", "李四")));

        verify(support).syncDisplayName(TENANT, 1001L, "李四");
    }

    /* ---- 法人归属同步（应用服务） ---- */

    @Test
    void syncLegalEntityShouldUpdateBindingAndRevokeTokens() {
        AccountRepository repository = Mockito.mock(AccountRepository.class);
        IamTransactions transactions = Mockito.mock(IamTransactions.class);
        IamTenantContext tenantContext = Mockito.mock(IamTenantContext.class);
        IamAuditWriter audit = Mockito.mock(IamAuditWriter.class);
        AccountTokenRevocationStore revocations = Mockito.mock(AccountTokenRevocationStore.class);
        AccountApplicationService service = new AccountApplicationService(repository, transactions,
                tenantContext, Mockito.mock(IamEventPublisher.class), Mockito.mock(KeycloakAdminClient.class),
                audit, provider(null), revocations);
        Mockito.when(tenantContext.requireTenantId()).thenReturn(TENANT);
        Mockito.when(transactions.execute(any(Supplier.class)))
                .thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(0)).get());
        when(repository.findPrimaryLegalEntityId(TENANT, 1001L)).thenReturn(5L);
        when(repository.updatePrimaryLegalEntity(eq(TENANT), eq(1001L), eq(66L), any(), any())).thenReturn(1);

        service.syncLegalEntity(1001L, 66L);

        verify(repository).updatePrimaryLegalEntity(eq(TENANT), eq(1001L), eq(66L), any(), any());
        verify(revocations).revokeAccountTokens(eq(TENANT), eq(1001L), any(Instant.class));
        verify(audit).writeTenantEvent(eq("ACCOUNT_LEGAL_ENTITY_CHANGED"), eq(1001L), any(), any(), any(), anyString());
    }

    @Test
    void syncLegalEntityShouldBeNoOpWhenUnchanged() {
        AccountRepository repository = Mockito.mock(AccountRepository.class);
        IamTransactions transactions = Mockito.mock(IamTransactions.class);
        IamTenantContext tenantContext = Mockito.mock(IamTenantContext.class);
        AccountApplicationService service = new AccountApplicationService(repository, transactions,
                tenantContext, Mockito.mock(IamEventPublisher.class), Mockito.mock(KeycloakAdminClient.class),
                Mockito.mock(IamAuditWriter.class), provider(null),
                Mockito.mock(AccountTokenRevocationStore.class));
        Mockito.when(tenantContext.requireTenantId()).thenReturn(TENANT);
        Mockito.when(transactions.execute(any(Supplier.class)))
                .thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(0)).get());
        when(repository.findPrimaryLegalEntityId(TENANT, 1001L)).thenReturn(66L);

        service.syncLegalEntity(1001L, 66L);

        verify(repository, never()).updatePrimaryLegalEntity(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void syncLegalEntityShouldThrowVersionConflictOnZeroRows() {
        AccountRepository repository = Mockito.mock(AccountRepository.class);
        IamTransactions transactions = Mockito.mock(IamTransactions.class);
        IamTenantContext tenantContext = Mockito.mock(IamTenantContext.class);
        AccountApplicationService service = new AccountApplicationService(repository, transactions,
                tenantContext, Mockito.mock(IamEventPublisher.class), Mockito.mock(KeycloakAdminClient.class),
                Mockito.mock(IamAuditWriter.class), provider(null),
                Mockito.mock(AccountTokenRevocationStore.class));
        Mockito.when(tenantContext.requireTenantId()).thenReturn(TENANT);
        Mockito.when(transactions.execute(any(Supplier.class)))
                .thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(0)).get());
        when(repository.findPrimaryLegalEntityId(TENANT, 1001L)).thenReturn(5L);
        when(repository.updatePrimaryLegalEntity(eq(TENANT), eq(1001L), eq(66L), any(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.syncLegalEntity(1001L, 66L))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getErrorCode())
                .isEqualTo(IamErrorCode.VERSION_CONFLICT);
    }

    /** 构造固定返回值的 ObjectProvider 桩。 */
    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = Mockito.mock(ObjectProvider.class);
        Mockito.when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
