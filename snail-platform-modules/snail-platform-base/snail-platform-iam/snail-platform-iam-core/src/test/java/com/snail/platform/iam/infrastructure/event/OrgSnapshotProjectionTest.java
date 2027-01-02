package com.snail.platform.iam.infrastructure.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.EventPermanentException;
import com.snail.platform.framework.event.EventScope;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.OrgSnapshotMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.OrgSnapshotPo;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * 组织快照投影测试：插入、更新、乱序保护、移动子树重算与契约破坏死信。
 */
class OrgSnapshotProjectionTest {

    private static final long TENANT = 1001L;

    private OrgSnapshotMapper mapper;
    private OrgSnapshotProjectionSupport support;
    private HrmOrganizationCreatedSnapshotProjector created;
    private HrmOrganizationUpdatedSnapshotProjector updated;

    @BeforeEach
    void setUp() {
        // Lambda 列解析依赖 MP 的 TableInfo 缓存，纯单测需手工初始化实体元数据
        if (TableInfoHelper.getTableInfo(OrgSnapshotPo.class) == null) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "test"),
                    OrgSnapshotPo.class);
        }
        mapper = mock(OrgSnapshotMapper.class);
        IamPersistence persistence = mock(IamPersistence.class);
        when(persistence.mapper(OrgSnapshotMapper.class)).thenReturn(mapper);
        support = new OrgSnapshotProjectionSupport(persistence);
        created = new HrmOrganizationCreatedSnapshotProjector(support);
        updated = new HrmOrganizationUpdatedSnapshotProjector(support);
    }

    private static OrgSnapshotPayload payload(Long orgId, Long parentId, String path, int version) {
        return new OrgSnapshotPayload(orgId, "DEPT-A", parentId, "DEPARTMENT", "ENABLED", version,
                2L, path, Map.of("zh-CN", "研发部", "en-US", "R&D"));
    }

    private static OrgSnapshotPo snapshot(Long orgId, String path, int version) {
        OrgSnapshotPo po = new OrgSnapshotPo();
        po.setTenantId(TENANT);
        po.setOrgId(orgId);
        po.setParentOrgId(1L);
        po.setLegalEntityId(2L);
        po.setOrgType("DEPARTMENT");
        po.setOrgCode("DEPT-A");
        po.setMaterializedPath(path);
        po.setStatus("ENABLED");
        po.setOrgName("研发部");
        po.setVersion(version);
        return po;
    }

    private <T> EventEnvelope<T> envelope(String eventType, T payload) {
        return new EventEnvelope<>(UUID.randomUUID().toString(), eventType, 1,
                Instant.now(), EventScope.TENANT, TENANT, null, null, "org-5", payload);
    }

    @Test
    void createdEventInsertsSnapshotRow() {
        when(mapper.selectOne(any(Wrapper.class))).thenReturn(null);

        created.onEvent(envelope("snail.hrm.organization.created.v1",
                payload(5L, 1L, "/1/2/5/", 0)));

        ArgumentCaptor<OrgSnapshotPo> captor = ArgumentCaptor.forClass(OrgSnapshotPo.class);
        verify(mapper).insert(captor.capture());
        OrgSnapshotPo inserted = captor.getValue();
        assertThat(inserted.getTenantId()).isEqualTo(TENANT);
        assertThat(inserted.getOrgId()).isEqualTo(5L);
        assertThat(inserted.getParentOrgId()).isEqualTo(1L);
        assertThat(inserted.getLegalEntityId()).isEqualTo(2L);
        assertThat(inserted.getOrgType()).isEqualTo("DEPARTMENT");
        assertThat(inserted.getOrgCode()).isEqualTo("DEPT-A");
        assertThat(inserted.getMaterializedPath()).isEqualTo("/1/2/5/");
        assertThat(inserted.getStatus()).isEqualTo("ENABLED");
        assertThat(inserted.getOrgName()).isEqualTo("研发部");
        assertThat(inserted.getVersion()).isZero();
    }

    @Test
    void updatedEventWithSamePathSkipsDescendantRematerialization() {
        when(mapper.selectOne(any(Wrapper.class))).thenReturn(snapshot(5L, "/1/2/5/", 1));

        updated.onEvent(envelope("snail.hrm.organization.updated.v1",
                payload(5L, 1L, "/1/2/5/", 2)));

        verify(mapper).update(any(OrgSnapshotPo.class), any(Wrapper.class));
        // 路径未变化不需要扫描后代
        verify(mapper, never()).selectList(any(Wrapper.class));
    }

    @Test
    void movedEventRematerializesDescendantPaths() {
        when(mapper.selectOne(any(Wrapper.class))).thenReturn(snapshot(5L, "/1/2/5/", 1));
        OrgSnapshotPo child = snapshot(7L, "/1/2/5/7/", 0);
        OrgSnapshotPo grandchild = snapshot(8L, "/1/2/5/7/8/", 0);
        when(mapper.selectList(any(Wrapper.class))).thenReturn(List.of(child, grandchild));

        updated.onEvent(envelope("snail.hrm.organization.updated.v1",
                payload(5L, 9L, "/1/9/5/", 2)));

        // 自身 1 次 + 两个后代各 1 次
        ArgumentCaptor<Wrapper> wrappers = ArgumentCaptor.forClass(Wrapper.class);
        verify(mapper, times(3)).update(any(OrgSnapshotPo.class), wrappers.capture());
        // 后代更新的参数中含有重算后的完整路径
        assertThat(wrappers.getAllValues().stream()
                .map(w -> ((com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<?>) w)
                        .getParamNameValuePairs().values())
                .flatMap(java.util.Collection::stream)
                .toList())
                .contains("/1/9/5/7/", "/1/9/5/7/8/");
    }

    @Test
    void staleVersionEventIsSkipped() {
        when(mapper.selectOne(any(Wrapper.class))).thenReturn(snapshot(5L, "/1/2/5/", 5));

        updated.onEvent(envelope("snail.hrm.organization.updated.v1",
                payload(5L, 1L, "/1/2/5/", 3)));

        verify(mapper, never()).update(any(OrgSnapshotPo.class), any(Wrapper.class));
        verify(mapper, never()).insert(any(OrgSnapshotPo.class));
    }

    @Test
    void brokenContractPayloadDiesPermanently() {
        assertThatThrownBy(() -> created.onEvent(envelope("snail.hrm.organization.created.v1",
                payload(5L, 1L, "/1/a/5/", 0))))
                .isInstanceOf(EventPermanentException.class);
        assertThatThrownBy(() -> created.onEvent(envelope("snail.hrm.organization.created.v1",
                new OrgSnapshotPayload(null, "DEPT-A", 1L, "DEPARTMENT", "ENABLED", 0,
                        2L, "/1/2/5/", Map.of()))))
                .isInstanceOf(EventPermanentException.class);
        assertThatThrownBy(() -> created.onEvent(envelope("snail.hrm.organization.created.v1",
                new OrgSnapshotPayload(5L, "DEPT-A", 1L, "DEPARTMENT", "ACTIVE", 0,
                        2L, "/1/2/5/", Map.of()))))
                .isInstanceOf(EventPermanentException.class);
        verify(mapper, never()).insert(any(OrgSnapshotPo.class));
    }
}
