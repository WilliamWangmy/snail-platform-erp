package com.snail.erp.common.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.snail.erp.common.application.notify.model.NotifyTemplateData;
import com.snail.erp.common.application.notify.model.NotifyTemplateI18nData;
import com.snail.erp.common.application.notify.model.NotifyTemplateVersionData;
import com.snail.erp.common.application.repository.NotifyTemplateRepository;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyTemplateI18nMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyTemplateMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyTemplateVersionMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyTemplateI18nPo;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyTemplatePo;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyTemplateVersionPo;
import com.snail.platform.framework.core.response.PageResult;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Repository;

/**
 * 通知模板持久化仓库实现：基于 MyBatis-Plus 完成模板头、版本与多语言内容的读写及 PO 转换。
 */
@Repository
public class NotifyTemplateRepositoryImpl implements NotifyTemplateRepository {

    /** 模板头 Mapper。 */
    private final NotifyTemplateMapper templateMapper;
    /** 模板版本 Mapper。 */
    private final NotifyTemplateVersionMapper versionMapper;
    /** 模板多语言 Mapper。 */
    private final NotifyTemplateI18nMapper i18nMapper;

    /**
     * 创建模板仓库实现。
     *
     * @param templateMapper 模板头 Mapper
     * @param versionMapper 模板版本 Mapper
     * @param i18nMapper 模板多语言 Mapper
     */
    public NotifyTemplateRepositoryImpl(NotifyTemplateMapper templateMapper,
                                        NotifyTemplateVersionMapper versionMapper,
                                        NotifyTemplateI18nMapper i18nMapper) {
        this.templateMapper = templateMapper;
        this.versionMapper = versionMapper;
        this.i18nMapper = i18nMapper;
    }

    @Override
    public NotifyTemplateData selectByCodeAndChannel(long tenantId, String templateCode, String channel) {
        return toTemplateData(templateMapper.selectByCodeAndChannel(tenantId, templateCode, channel));
    }

    @Override
    public void insertTemplate(NotifyTemplateData data) {
        NotifyTemplatePo po = toTemplatePo(data);
        templateMapper.insert(po);
        data.id = po.id;
    }

    @Override
    public PageResult<NotifyTemplateData> pageTemplates(long tenantId, String templateCode, String channel,
                                                        String category, String status, int page, int size) {
        QueryWrapper<NotifyTemplatePo> wrapper = new QueryWrapper<>();
        wrapper.eq("tenant_id", tenantId);
        if (templateCode != null && !templateCode.isBlank()) {
            wrapper.like("template_code", templateCode.trim());
        }
        if (channel != null && !channel.isBlank()) {
            wrapper.eq("channel", channel.trim());
        }
        if (category != null && !category.isBlank()) {
            wrapper.eq("category", category.trim());
        }
        if (status != null && !status.isBlank()) {
            wrapper.eq("status", status.trim());
        }
        long total = templateMapper.selectCount(wrapper);
        wrapper.orderByDesc("id").last("LIMIT " + size + " OFFSET " + ((long) (page - 1) * size));
        List<NotifyTemplateData> items = templateMapper.selectList(wrapper).stream()
                .map(NotifyTemplateRepositoryImpl::toTemplateData).toList();
        return PageResult.of(items, total, page, size);
    }

    @Override
    public NotifyTemplateData selectByIdAndTenant(long tenantId, long id) {
        return toTemplateData(templateMapper.selectByIdAndTenant(tenantId, id));
    }

    @Override
    public NotifyTemplateData selectByIdAndTenantForUpdate(long tenantId, long id) {
        return toTemplateData(templateMapper.selectByIdAndTenantForUpdate(tenantId, id));
    }

    @Override
    public void updateTemplate(NotifyTemplateData data) {
        templateMapper.updateById(toTemplatePo(data));
    }

    @Override
    public int selectMaxVersionNo(long tenantId, long templateId) {
        return versionMapper.selectMaxVersionNo(tenantId, templateId);
    }

    @Override
    public void insertVersion(NotifyTemplateVersionData data) {
        NotifyTemplateVersionPo po = toVersionPo(data);
        versionMapper.insert(po);
        data.id = po.id;
    }

    @Override
    public int updateDraftVersion(long tenantId, long versionId, String variableSchema, int expectedVersion,
                                  long actorId, String actorName, Instant now) {
        return versionMapper.updateDraft(tenantId, versionId, variableSchema, expectedVersion, actorId, actorName, now);
    }

    @Override
    public NotifyTemplateVersionData selectVersionByIdAndTenant(long tenantId, long versionId) {
        return toVersionData(versionMapper.selectByIdAndTenant(tenantId, versionId));
    }

    @Override
    public int retirePublishedVersions(long tenantId, long templateId, long actorId, String actorName, Instant now) {
        return versionMapper.retirePublished(tenantId, templateId, actorId, actorName, now);
    }

    @Override
    public int publishDraftVersion(long tenantId, long versionId, int expectedVersion, long actorId,
                                   String actorName, Instant now) {
        return versionMapper.publishDraft(tenantId, versionId, expectedVersion, actorId, actorName, now);
    }

    @Override
    public NotifyTemplateVersionData selectVersionByTemplateAndNo(long tenantId, long templateId, int versionNo) {
        return toVersionData(versionMapper.selectByTemplateAndNo(tenantId, templateId, versionNo));
    }

    @Override
    public List<NotifyTemplateVersionData> listVersionsByTemplate(long tenantId, long templateId) {
        return versionMapper.selectListByTemplate(tenantId, templateId).stream()
                .map(NotifyTemplateRepositoryImpl::toVersionData).toList();
    }

    @Override
    public void insertI18n(NotifyTemplateI18nData data) {
        NotifyTemplateI18nPo po = new NotifyTemplateI18nPo();
        BeanUtils.copyProperties(data, po);
        i18nMapper.insert(po);
        data.id = po.id;
    }

    @Override
    public List<NotifyTemplateI18nData> listI18nByVersion(long tenantId, long versionId) {
        return i18nMapper.selectByVersion(tenantId, versionId).stream()
                .map(NotifyTemplateRepositoryImpl::toI18nData).toList();
    }

    @Override
    public int deleteI18nByVersion(long tenantId, long versionId) {
        return i18nMapper.deleteByVersion(tenantId, versionId);
    }

    @Override
    public List<String> listDistinctCategories(long tenantId) {
        return templateMapper.selectDistinctCategories(tenantId);
    }

    /**
     * 模板 PO 转应用数据。
     */
    private static NotifyTemplateData toTemplateData(NotifyTemplatePo po) {
        if (po == null) {
            return null;
        }
        NotifyTemplateData data = new NotifyTemplateData();
        BeanUtils.copyProperties(po, data);
        return data;
    }

    /**
     * 应用数据转模板 PO。
     */
    private static NotifyTemplatePo toTemplatePo(NotifyTemplateData data) {
        NotifyTemplatePo po = new NotifyTemplatePo();
        BeanUtils.copyProperties(data, po);
        return po;
    }

    /**
     * 版本 PO 转应用数据。
     */
    private static NotifyTemplateVersionData toVersionData(NotifyTemplateVersionPo po) {
        if (po == null) {
            return null;
        }
        NotifyTemplateVersionData data = new NotifyTemplateVersionData();
        BeanUtils.copyProperties(po, data);
        return data;
    }

    /**
     * 应用数据转版本 PO。
     */
    private static NotifyTemplateVersionPo toVersionPo(NotifyTemplateVersionData data) {
        NotifyTemplateVersionPo po = new NotifyTemplateVersionPo();
        BeanUtils.copyProperties(data, po);
        return po;
    }

    /**
     * 多语言 PO 转应用数据。
     */
    private static NotifyTemplateI18nData toI18nData(NotifyTemplateI18nPo po) {
        NotifyTemplateI18nData data = new NotifyTemplateI18nData();
        BeanUtils.copyProperties(po, data);
        return data;
    }
}
