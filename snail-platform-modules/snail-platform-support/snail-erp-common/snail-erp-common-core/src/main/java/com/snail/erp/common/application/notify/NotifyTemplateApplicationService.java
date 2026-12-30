package com.snail.erp.common.application.notify;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.api.notify.CreateTemplateRequest;
import com.snail.erp.common.api.notify.CreateTemplateVersionRequest;
import com.snail.erp.common.api.notify.NotifyTemplateDetailDto;
import com.snail.erp.common.api.notify.NotifyTemplateDto;
import com.snail.erp.common.api.notify.PreviewTemplateRequest;
import com.snail.erp.common.api.notify.PreviewTemplateResponse;
import com.snail.erp.common.api.notify.TemplateContentDto;
import com.snail.erp.common.api.notify.TemplateContentRequest;
import com.snail.erp.common.api.notify.TemplateVersionDto;
import com.snail.erp.common.api.notify.TemplateVersionSummaryDto;
import com.snail.erp.common.api.notify.UpdateTemplateRequest;
import com.snail.erp.common.api.notify.UpdateTemplateVersionRequest;
import com.snail.erp.common.application.notify.TemplateRenderer.RenderedTemplate;
import com.snail.erp.common.config.CommonContext;
import com.snail.erp.common.config.CommonPersistence;
import com.snail.erp.common.config.CommonProperties;
import com.snail.erp.common.config.CommonTransactions;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyTemplateI18nMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyTemplateMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyTemplateVersionMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyTemplateI18nPo;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyTemplatePo;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyTemplateVersionPo;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.PageResult;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 通知模板应用服务：模板头 CRUD、版本草稿/发布、启停与预览。
 *
 * <p>版本号分配与发布在 common 事务内锁定模板头行串行化；版本状态迁移全部使用带原状态与版本号的 CAS 更新，
 * 并发冲突统一映射为 {@code COMMON_NOTIFY_TEMPLATE_PUBLISH_CONFLICT}。</p>
 */
@Service
public class NotifyTemplateApplicationService {

    /** 编码格式：大写字母开头，允许大写字母/数字/下划线，长度 2-64。 */
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{1,63}$");
    /** P0 唯一支持的通道。 */
    private static final String CHANNEL_IN_APP = "IN_APP";
    /** 模板允许的分类。 */
    private static final Set<String> TEMPLATE_CATEGORIES = Set.of("SYSTEM", "SECURITY", "BUSINESS", "APPROVAL");
    /** 默认分类。 */
    private static final String DEFAULT_CATEGORY = "BUSINESS";
    /** 状态：草稿。 */
    private static final String STATUS_DRAFT = "DRAFT";
    /** 状态：启用。 */
    private static final String STATUS_ENABLED = "ENABLED";
    /** 状态：停用。 */
    private static final String STATUS_DISABLED = "DISABLED";
    /** 版本状态：已发布。 */
    private static final String VERSION_PUBLISHED = "PUBLISHED";
    /** 模板名称最大长度。 */
    private static final int MAX_NAME_LENGTH = 128;

    /** 持久化入口。 */
    private final CommonPersistence persistence;
    /** 模块事务模板。 */
    private final CommonTransactions transactions;
    /** 可信上下文。 */
    private final CommonContext context;
    /** 通知配置。 */
    private final CommonProperties properties;
    /** 模板渲染器（schema/源码校验复用）。 */
    private final TemplateRenderer renderer;

    /**
     * 创建模板应用服务。
     *
     * @param persistence 持久化入口
     * @param transactions 模块事务模板
     * @param context 可信上下文
     * @param properties 配置属性
     * @param renderer 模板渲染器
     */
    public NotifyTemplateApplicationService(CommonPersistence persistence, CommonTransactions transactions,
                                            CommonContext context, CommonProperties properties,
                                            TemplateRenderer renderer) {
        this.persistence = persistence;
        this.transactions = transactions;
        this.context = context;
        this.properties = properties;
        this.renderer = renderer;
    }

    /**
     * 创建模板头，初始 DRAFT 且 active_version 为空；编码/通道/分类创建后不可改。
     *
     * @param request 创建请求
     * @return 模板视图
     */
    public NotifyTemplateDto create(CreateTemplateRequest request) {
        long tenantId = context.requireTenantId();
        String templateCode = request.templateCode() == null ? "" : request.templateCode().trim();
        if (!CODE_PATTERN.matcher(templateCode).matches()) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                    "templateCode");
        }
        String channel = request.channel() == null || request.channel().isBlank()
                ? CHANNEL_IN_APP : request.channel().trim();
        if (!CHANNEL_IN_APP.equals(channel)) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "channel");
        }
        String category = request.category() == null || request.category().isBlank()
                ? DEFAULT_CATEGORY : request.category().trim();
        if (!TEMPLATE_CATEGORIES.contains(category)) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                    "category");
        }
        String name = request.name() == null ? "" : request.name().trim();
        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "name");
        }
        Instant now = context.now();
        long actorId = context.actorId();
        String actorName = context.actorName();
        NotifyTemplatePo po = new NotifyTemplatePo();
        po.tenantId = tenantId;
        po.templateCode = templateCode;
        po.channel = channel;
        po.category = category;
        po.name = name;
        po.status = STATUS_DRAFT;
        po.activeVersion = null;
        po.creatorId = actorId;
        po.creatorName = actorName;
        po.createTime = now;
        po.updaterId = actorId;
        po.updaterName = actorName;
        po.updateTime = now;
        po.version = 0;
        try {
            transactions.execute(() -> {
                if (templateMapper().selectByCodeAndChannel(tenantId, templateCode, channel) != null) {
                    throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_CODE_CONFLICT);
                }
                templateMapper().insert(po);
                return null;
            });
        } catch (DuplicateKeyException ex) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_CODE_CONFLICT);
        }
        return toHeaderDto(po);
    }

    /**
     * 分页查询当前租户模板。
     *
     * @param templateCode 模板编码模糊过滤
     * @param channel 通道精确过滤
     * @param category 分类精确过滤
     * @param status 状态精确过滤
     * @param page 页码从 1 开始
     * @param size 每页数量
     * @return 分页结果
     */
    public PageResult<NotifyTemplateDto> list(String templateCode, String channel, String category, String status,
                                              int page, int size) {
        long tenantId = context.requireTenantId();
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 200);
        return transactions.read(() -> {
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
            long total = templateMapper().selectCount(wrapper);
            wrapper.orderByDesc("id").last("LIMIT " + safeSize + " OFFSET " + ((long) (safePage - 1) * safeSize));
            List<NotifyTemplateDto> items = templateMapper().selectList(wrapper).stream()
                    .map(this::toHeaderDto).toList();
            return PageResult.of(items, total, safePage, safeSize);
        });
    }

    /**
     * 查询模板详情（含版本摘要列表，按版本号倒序）。
     *
     * @param id 模板主键
     * @return 模板详情
     */
    public NotifyTemplateDetailDto get(long id) {
        long tenantId = context.requireTenantId();
        return transactions.read(() -> {
            NotifyTemplatePo po = templateMapper().selectByIdAndTenant(tenantId, id);
            if (po == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_FOUND);
            }
            List<NotifyTemplateVersionPo> versions = versionMapper().selectListByTemplate(tenantId, id);
            List<TemplateVersionSummaryDto> summaries = new ArrayList<>();
            for (int i = versions.size() - 1; i >= 0; i--) {
                NotifyTemplateVersionPo v = versions.get(i);
                summaries.add(new TemplateVersionSummaryDto(v.id, v.versionNo, v.status, v.publishedById,
                        v.publishedByName, v.publishedAt, v.updateTime));
            }
            return new NotifyTemplateDetailDto(po.id, po.templateCode, po.channel, po.category, po.name, po.status,
                    po.activeVersion, po.version, po.createTime, po.updateTime, summaries);
        });
    }

    /**
     * 更新模板名称（编码/通道/分类不可改）；携带 version 时做乐观锁校验。
     *
     * @param id 模板主键
     * @param request 更新请求
     * @return 更新后模板视图
     */
    public NotifyTemplateDto update(long id, UpdateTemplateRequest request) {
        long tenantId = context.requireTenantId();
        String name = request.name() == null ? "" : request.name().trim();
        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "name");
        }
        Instant now = context.now();
        long actorId = context.actorId();
        String actorName = context.actorName();
        return transactions.execute(() -> {
            NotifyTemplatePo po = templateMapper().selectByIdAndTenantForUpdate(tenantId, id);
            if (po == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_FOUND);
            }
            if (request.version() != null && !request.version().equals(po.version)) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.CONFLICT);
            }
            po.name = name;
            po.updaterId = actorId;
            po.updaterName = actorName;
            po.updateTime = now;
            po.version = po.version + 1;
            templateMapper().updateById(po);
            return toHeaderDto(po);
        });
    }

    /**
     * 为模板创建新草稿版本：锁定模板行后取 max(version_no)+1，写入语言内容。
     *
     * @param templateId 模板主键
     * @param request 创建版本请求
     * @return 新版本详情
     */
    public TemplateVersionDto createVersion(long templateId, CreateTemplateVersionRequest request) {
        long tenantId = context.requireTenantId();
        List<TemplateContentRequest> contents = validateContents(request.contents(), request.variableSchema());
        String schema = normalizeSchema(request.variableSchema());
        Instant now = context.now();
        long actorId = context.actorId();
        String actorName = context.actorName();
        return transactions.execute(() -> {
            NotifyTemplatePo template = templateMapper().selectByIdAndTenantForUpdate(tenantId, templateId);
            if (template == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_FOUND);
            }
            int nextNo = versionMapper().selectMaxVersionNo(tenantId, templateId) + 1;
            NotifyTemplateVersionPo version = new NotifyTemplateVersionPo();
            version.tenantId = tenantId;
            version.templateId = templateId;
            version.versionNo = nextNo;
            version.status = STATUS_DRAFT;
            version.variableSchema = schema;
            version.creatorId = actorId;
            version.creatorName = actorName;
            version.createTime = now;
            version.updaterId = actorId;
            version.updaterName = actorName;
            version.updateTime = now;
            version.version = 0;
            try {
                versionMapper().insert(version);
            } catch (DuplicateKeyException ex) {
                // 行锁外仍出现重复版本号说明并发异常，统一按发布冲突返回
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_PUBLISH_CONFLICT);
            }
            for (TemplateContentRequest content : contents) {
                NotifyTemplateI18nPo i18n = new NotifyTemplateI18nPo();
                i18n.tenantId = tenantId;
                i18n.versionId = version.id;
                i18n.locale = content.locale().trim();
                i18n.subject = content.subject();
                i18n.content = content.content();
                i18n.createTime = now;
                i18n.updateTime = now;
                i18nMapper().insert(i18n);
            }
            return toVersionDto(version, i18nMapper().selectByVersion(tenantId, version.id));
        });
    }

    /**
     * 查询模板版本列表。
     *
     * @param templateId 模板主键
     * @return 版本摘要列表（版本号倒序）
     */
    public List<TemplateVersionSummaryDto> listVersions(long templateId) {
        long tenantId = context.requireTenantId();
        return transactions.read(() -> {
            NotifyTemplatePo template = templateMapper().selectByIdAndTenant(tenantId, templateId);
            if (template == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_FOUND);
            }
            return versionMapper().selectListByTemplate(tenantId, templateId).stream()
                    .sorted((a, b) -> Integer.compare(b.versionNo, a.versionNo))
                    .map(v -> new TemplateVersionSummaryDto(v.id, v.versionNo, v.status, v.publishedById,
                            v.publishedByName, v.publishedAt, v.updateTime))
                    .toList();
        });
    }

    /**
     * 查询版本详情（含各语言内容）。
     *
     * @param templateId 模板主键
     * @param versionNo 版本号
     * @return 版本详情
     */
    public TemplateVersionDto getVersion(long templateId, long versionNo) {
        long tenantId = context.requireTenantId();
        return transactions.read(() -> {
            NotifyTemplateVersionPo version = requireVersion(tenantId, templateId, versionNo);
            return toVersionDto(version, i18nMapper().selectByVersion(tenantId, version.id));
        });
    }

    /**
     * 更新草稿版本：仅 DRAFT 可改，整体替换变量 schema 与语言内容。
     *
     * @param templateId 模板主键
     * @param versionNo 版本号
     * @param request 更新请求
     * @return 更新后版本详情
     */
    public TemplateVersionDto updateVersion(long templateId, long versionNo, UpdateTemplateVersionRequest request) {
        long tenantId = context.requireTenantId();
        List<TemplateContentRequest> contents = validateContents(request.contents(), request.variableSchema());
        String schema = normalizeSchema(request.variableSchema());
        Instant now = context.now();
        long actorId = context.actorId();
        String actorName = context.actorName();
        return transactions.execute(() -> {
            NotifyTemplatePo template = templateMapper().selectByIdAndTenantForUpdate(tenantId, templateId);
            if (template == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_FOUND);
            }
            NotifyTemplateVersionPo version = requireVersion(tenantId, templateId, versionNo);
            if (!STATUS_DRAFT.equals(version.status)) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_VERSION_IMMUTABLE);
            }
            int updated = versionMapper().updateDraft(tenantId, version.id, schema, version.version, actorId,
                    actorName, now);
            if (updated == 0) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_PUBLISH_CONFLICT);
            }
            i18nMapper().deleteByVersion(tenantId, version.id);
            for (TemplateContentRequest content : contents) {
                NotifyTemplateI18nPo i18n = new NotifyTemplateI18nPo();
                i18n.tenantId = tenantId;
                i18n.versionId = version.id;
                i18n.locale = content.locale().trim();
                i18n.subject = content.subject();
                i18n.content = content.content();
                i18n.createTime = now;
                i18n.updateTime = now;
                i18nMapper().insert(i18n);
            }
            NotifyTemplateVersionPo fresh = versionMapper().selectByIdAndTenant(tenantId, version.id);
            return toVersionDto(fresh, i18nMapper().selectByVersion(tenantId, version.id));
        });
    }

    /**
     * 发布草稿版本：旧 PUBLISHED 退役，新版本 PUBLISHED，模板 active_version 指向新版本并启用（DISABLED 保持停用）。
     *
     * @param templateId 模板主键
     * @param versionNo 版本号
     * @return 发布后版本详情
     */
    public TemplateVersionDto publish(long templateId, long versionNo) {
        long tenantId = context.requireTenantId();
        Instant now = context.now();
        long actorId = context.actorId();
        String actorName = context.actorName();
        return transactions.execute(() -> {
            NotifyTemplatePo template = templateMapper().selectByIdAndTenantForUpdate(tenantId, templateId);
            if (template == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_FOUND);
            }
            NotifyTemplateVersionPo version = requireVersion(tenantId, templateId, versionNo);
            if (!STATUS_DRAFT.equals(version.status)) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_PUBLISH_CONFLICT);
            }
            // 校验默认 locale 内容存在且非空，schema 必须合法
            List<NotifyTemplateI18nPo> contents = i18nMapper().selectByVersion(tenantId, version.id);
            String defaultLocale = properties.getNotify().getDefaultLocale();
            NotifyTemplateI18nPo defaultContent = contents.stream()
                    .filter(c -> defaultLocale.equalsIgnoreCase(c.locale)).findFirst().orElse(null);
            if (defaultContent == null || defaultContent.subject == null || defaultContent.subject.isBlank()
                    || defaultContent.content == null || defaultContent.content.isBlank()) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_PUBLISH_CONFLICT);
            }
            renderer.validateSchema(version.variableSchema);
            // 先退役旧版本，再 CAS 发布当前草稿
            versionMapper().retirePublished(tenantId, templateId, actorId, actorName, now);
            int published = versionMapper().publishDraft(tenantId, version.id, version.version, actorId, actorName, now);
            if (published == 0) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_PUBLISH_CONFLICT);
            }
            template.activeVersion = version.versionNo;
            if (STATUS_DRAFT.equals(template.status)) {
                template.status = STATUS_ENABLED;
            }
            template.updaterId = actorId;
            template.updaterName = actorName;
            template.updateTime = now;
            template.version = template.version + 1;
            templateMapper().updateById(template);
            NotifyTemplateVersionPo fresh = versionMapper().selectByIdAndTenant(tenantId, version.id);
            return toVersionDto(fresh, contents);
        });
    }

    /**
     * 预览渲染：按版本与 locale 回退取内容渲染，不发送、不创建消息。
     *
     * @param templateId 模板主键
     * @param versionNo 版本号
     * @param request 预览请求（locale 与示例变量）
     * @return 渲染结果
     */
    public PreviewTemplateResponse preview(long templateId, long versionNo, PreviewTemplateRequest request) {
        long tenantId = context.requireTenantId();
        CommonProperties.Notify cfg = properties.getNotify();
        return transactions.read(() -> {
            NotifyTemplateVersionPo version = requireVersion(tenantId, templateId, versionNo);
            List<NotifyTemplateI18nPo> contents = i18nMapper().selectByVersion(tenantId, version.id);
            List<String> available = contents.stream().map(c -> c.locale).toList();
            String requested = request == null ? null : request.locale();
            String resolved = NotifyLocaleSupport.resolveContentLocale(available, requested, cfg.getDefaultLocale());
            if (resolved == null) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                        "locale");
            }
            NotifyTemplateI18nPo content = contents.stream()
                    .filter(c -> c.locale.equalsIgnoreCase(resolved)).findFirst().orElseThrow();
            Map<String, Object> variables = request == null || request.variables() == null
                    ? Map.of() : request.variables();
            RenderedTemplate rendered = renderer.render(content.subject, content.content, version.variableSchema,
                    variables);
            return new PreviewTemplateResponse(rendered.subject(), rendered.content(), content.locale,
                    version.versionNo);
        });
    }

    /**
     * 启用模板：要求 active_version 非空且对应版本当前为 PUBLISHED。
     *
     * @param id 模板主键
     * @return 更新后模板视图
     */
    public NotifyTemplateDto enable(long id) {
        long tenantId = context.requireTenantId();
        Instant now = context.now();
        long actorId = context.actorId();
        String actorName = context.actorName();
        return transactions.execute(() -> {
            NotifyTemplatePo po = templateMapper().selectByIdAndTenantForUpdate(tenantId, id);
            if (po == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_FOUND);
            }
            if (po.activeVersion == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_ACTIVE);
            }
            NotifyTemplateVersionPo active = versionMapper().selectByTemplateAndNo(tenantId, id, po.activeVersion);
            if (active == null || !VERSION_PUBLISHED.equals(active.status)) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_ACTIVE);
            }
            if (!STATUS_ENABLED.equals(po.status)) {
                po.status = STATUS_ENABLED;
                po.updaterId = actorId;
                po.updaterName = actorName;
                po.updateTime = now;
                po.version = po.version + 1;
                templateMapper().updateById(po);
            }
            return toHeaderDto(po);
        });
    }

    /**
     * 停用模板：仅改模板头状态为 DISABLED（幂等）。
     *
     * @param id 模板主键
     * @return 更新后模板视图
     */
    public NotifyTemplateDto disable(long id) {
        long tenantId = context.requireTenantId();
        Instant now = context.now();
        long actorId = context.actorId();
        String actorName = context.actorName();
        return transactions.execute(() -> {
            NotifyTemplatePo po = templateMapper().selectByIdAndTenantForUpdate(tenantId, id);
            if (po == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_FOUND);
            }
            if (!STATUS_DISABLED.equals(po.status)) {
                po.status = STATUS_DISABLED;
                po.updaterId = actorId;
                po.updaterName = actorName;
                po.updateTime = now;
                po.version = po.version + 1;
                templateMapper().updateById(po);
            }
            return toHeaderDto(po);
        });
    }

    /**
     * 校验并规范化版本请求内容：至少包含默认 locale，locale 必须在 supportedLocales，subject ≤200，
     * content ≤maxMessageContentLength，且模板源码无风险语法、变量 schema 合法。
     *
     * @param contents 语言内容列表
     * @param variableSchema 变量 schema
     * @return 校验后的内容列表
     */
    private List<TemplateContentRequest> validateContents(List<TemplateContentRequest> contents,
                                                         String variableSchema) {
        CommonProperties.Notify cfg = properties.getNotify();
        if (contents == null || contents.isEmpty()) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                    "contents");
        }
        renderer.validateSchema(variableSchema);
        Set<String> seenLocales = new HashSet<>();
        boolean hasDefault = false;
        for (TemplateContentRequest content : contents) {
            if (content == null || content.locale() == null || content.locale().isBlank()) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                        "locale");
            }
            String locale = NotifyLocaleSupport.requireSupported(content.locale(), cfg);
            if (!seenLocales.add(locale.toLowerCase())) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                        "locale");
            }
            if (cfg.getDefaultLocale().equalsIgnoreCase(locale) || cfg.getDefaultLocale().equalsIgnoreCase(
                    content.locale().trim())) {
                hasDefault = true;
            }
            String subject = content.subject();
            String body = content.content();
            if (subject == null || subject.isBlank() || subject.length() > TemplateRenderer.MAX_SUBJECT_LENGTH) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                        "subject");
            }
            if (body == null || body.isBlank() || body.length() > cfg.getMaxMessageContentLength()) {
                throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                        "content");
            }
            renderer.validateSource(subject, "subject");
            renderer.validateSource(body, "content");
        }
        if (!hasDefault) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                    "defaultLocale");
        }
        return contents;
    }

    /**
     * 规范化变量 schema：空白返回 null，否则返回去空白后的原 JSON 字符串。
     *
     * @param schema 原始 schema
     * @return 规范化 schema
     */
    private String normalizeSchema(String schema) {
        if (schema == null || schema.isBlank()) {
            return null;
        }
        return schema.trim();
    }

    /**
     * 按模板与版本号加载版本，并校验版本归属当前模板。
     *
     * @param tenantId 租户 ID
     * @param templateId 模板主键
     * @param versionNo 版本号
     * @return 版本 PO
     */
    private NotifyTemplateVersionPo requireVersion(long tenantId, long templateId, long versionNo) {
        NotifyTemplateVersionPo version = versionMapper().selectByTemplateAndNo(tenantId, templateId, (int) versionNo);
        if (version == null || version.templateId == null || version.templateId != templateId) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_TEMPLATE_NOT_FOUND);
        }
        return version;
    }

    /**
     * 模板头转 DTO。
     *
     * @param po 模板 PO
     * @return 模板视图
     */
    private NotifyTemplateDto toHeaderDto(NotifyTemplatePo po) {
        return new NotifyTemplateDto(po.id, po.templateCode, po.channel, po.category, po.name, po.status,
                po.activeVersion, po.version, po.createTime, po.updateTime);
    }

    /**
     * 版本 PO 与语言内容转详情 DTO。
     *
     * @param version 版本 PO
     * @param contents 语言内容 PO 列表
     * @return 版本详情
     */
    private TemplateVersionDto toVersionDto(NotifyTemplateVersionPo version, List<NotifyTemplateI18nPo> contents) {
        List<TemplateContentDto> dtos = new ArrayList<>();
        // 默认 locale 置前，其余按 locale 升序，便于前端展示
        String defaultLocale = properties.getNotify().getDefaultLocale();
        Map<String, NotifyTemplateI18nPo> ordered = new LinkedHashMap<>();
        for (NotifyTemplateI18nPo c : contents) {
            if (defaultLocale.equalsIgnoreCase(c.locale)) {
                ordered.put(c.locale, c);
            }
        }
        for (NotifyTemplateI18nPo c : contents) {
            ordered.putIfAbsent(c.locale, c);
        }
        for (NotifyTemplateI18nPo c : ordered.values()) {
            dtos.add(new TemplateContentDto(c.locale, c.subject, c.content));
        }
        return new TemplateVersionDto(version.id, version.templateId, version.versionNo, version.status,
                version.variableSchema, dtos, version.publishedById, version.publishedByName, version.publishedAt,
                version.version, version.createTime, version.updateTime);
    }

    /** @return 模板头 Mapper */
    private NotifyTemplateMapper templateMapper() {
        return persistence.mapper(NotifyTemplateMapper.class);
    }

    /** @return 模板版本 Mapper */
    private NotifyTemplateVersionMapper versionMapper() {
        return persistence.mapper(NotifyTemplateVersionMapper.class);
    }

    /** @return 模板多语言 Mapper */
    private NotifyTemplateI18nMapper i18nMapper() {
        return persistence.mapper(NotifyTemplateI18nMapper.class);
    }
}
