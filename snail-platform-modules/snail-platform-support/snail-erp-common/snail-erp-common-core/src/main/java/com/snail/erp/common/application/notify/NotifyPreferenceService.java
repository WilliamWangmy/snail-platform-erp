package com.snail.erp.common.application.notify;

import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.api.notify.NotifyPreferenceDto;
import com.snail.erp.common.api.notify.PreferenceItemRequest;
import com.snail.erp.common.api.notify.UpdatePreferencesRequest;
import com.snail.erp.common.application.notify.model.NotifyPreferenceData;
import com.snail.erp.common.application.repository.NotifyPreferenceRepository;
import com.snail.erp.common.application.repository.NotifyTemplateRepository;
import com.snail.erp.common.config.CommonContext;
import com.snail.erp.common.config.CommonTransactions;
import com.snail.platform.framework.core.error.BizException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 用户通知偏好服务：查询/修改本人分类级站内信开关；SYSTEM/SECURITY 为强制分类，不允许关闭且不可改。
 */
@Service
public class NotifyPreferenceService {

    /** 系统默认分类及其固定展示顺序。 */
    private static final List<String> DEFAULT_CATEGORIES = List.of("SYSTEM", "SECURITY", "BUSINESS", "APPROVAL");
    /** 强制分类：始终接收站内信。 */
    private static final Set<String> MANDATORY_CATEGORIES = Set.of("SYSTEM", "SECURITY");

    /** 用户通知偏好持久化仓库。 */
    private final NotifyPreferenceRepository preferenceRepository;
    /** 通知模板持久化仓库。 */
    private final NotifyTemplateRepository templateRepository;
    /** 模块事务模板。 */
    private final CommonTransactions transactions;
    /** 可信上下文。 */
    private final CommonContext context;

    /**
     * 创建偏好服务。
     *
     * @param preferenceRepository 用户通知偏好持久化仓库
     * @param templateRepository 通知模板持久化仓库
     * @param transactions 模块事务模板
     * @param context 可信上下文
     */
    public NotifyPreferenceService(NotifyPreferenceRepository preferenceRepository,
                                   NotifyTemplateRepository templateRepository,
                                   CommonTransactions transactions, CommonContext context) {
        this.preferenceRepository = preferenceRepository;
        this.templateRepository = templateRepository;
        this.transactions = transactions;
        this.context = context;
    }

    /**
     * 查询本人全部偏好：系统默认分类 + 当前租户模板已使用的分类，无记录默认开启。
     *
     * @return 分类偏好列表
     */
    public List<NotifyPreferenceDto> getMyPreferences() {
        long tenantId = context.requireTenantId();
        long userId = NotifyUserSupport.requireUserId(context);
        return transactions.read(() -> loadPreferences(tenantId, userId));
    }

    /**
     * 更新本人偏好：逐项 upsert，强制分类不允许关闭；返回更新后的完整偏好列表。
     *
     * @param request 修改请求
     * @return 更新后的完整偏好列表
     */
    public List<NotifyPreferenceDto> updateMyPreferences(UpdatePreferencesRequest request) {
        long tenantId = context.requireTenantId();
        long userId = NotifyUserSupport.requireUserId(context);
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                    "items");
        }
        Instant now = context.now();
        return transactions.execute(() -> {
            for (PreferenceItemRequest item : request.items()) {
                if (item == null || item.category() == null || item.category().isBlank()
                        || item.inAppEnabled() == null) {
                    throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR,
                            "items");
                }
                String category = item.category().trim().toUpperCase(Locale.ROOT);
                // 强制分类禁止关闭：关闭请求直接拒绝
                if (MANDATORY_CATEGORIES.contains(category) && !item.inAppEnabled()) {
                    throw new BizException(CommonErrorCode.COMMON_NOTIFY_PREFERENCE_IMMUTABLE);
                }
                int enabled = item.inAppEnabled() ? 1 : 0;
                NotifyPreferenceData existing =
                        preferenceRepository.selectByUserAndCategory(tenantId, userId, category);
                if (existing == null) {
                    NotifyPreferenceData po = new NotifyPreferenceData();
                    po.tenantId = tenantId;
                    po.userId = userId;
                    po.category = category;
                    po.inAppEnabled = enabled;
                    po.createTime = now;
                    po.updateTime = now;
                    po.version = 0;
                    try {
                        preferenceRepository.insertPreference(po);
                    } catch (DuplicateKeyException ex) {
                        // 并发首次写入：回查后走更新
                        NotifyPreferenceData raced =
                                preferenceRepository.selectByUserAndCategory(tenantId, userId, category);
                        if (raced != null) {
                            raced.inAppEnabled = enabled;
                            raced.updateTime = now;
                            raced.version = raced.version + 1;
                            preferenceRepository.updatePreference(raced);
                        }
                    }
                } else {
                    existing.inAppEnabled = enabled;
                    existing.updateTime = now;
                    existing.version = existing.version + 1;
                    preferenceRepository.updatePreference(existing);
                }
            }
            return loadPreferences(tenantId, userId);
        });
    }

    /**
     * 汇总分类并填充本人偏好；强制分类始终返回开启。
     *
     * @param tenantId 租户 ID
     * @param userId 用户 ID
     * @return 偏好视图列表
     */
    private List<NotifyPreferenceDto> loadPreferences(long tenantId, long userId) {
        Set<String> categories = new LinkedHashSet<>(DEFAULT_CATEGORIES);
        List<String> templateCategories = templateRepository.listDistinctCategories(tenantId);
        if (templateCategories != null) {
            for (String c : templateCategories) {
                if (c != null && !c.isBlank()) {
                    categories.add(c.trim().toUpperCase(Locale.ROOT));
                }
            }
        }
        Map<String, NotifyPreferenceData> byCategory = new LinkedHashMap<>();
        for (NotifyPreferenceData po : preferenceRepository.selectByUser(tenantId, userId)) {
            byCategory.put(po.category, po);
        }
        List<NotifyPreferenceDto> result = new ArrayList<>();
        for (String category : categories) {
            boolean mandatory = MANDATORY_CATEGORIES.contains(category);
            NotifyPreferenceData po = byCategory.get(category);
            boolean enabled = po == null || po.inAppEnabled == null || po.inAppEnabled == 1;
            result.add(new NotifyPreferenceDto(category, mandatory || enabled, mandatory));
        }
        return result;
    }

}
