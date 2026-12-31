package com.snail.platform.iam.domain.repository;

import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.iam.api.dto.audit.AuditView;
import com.snail.platform.iam.domain.model.AuditLogEntry;
import com.snail.platform.iam.domain.model.AuditLogQuery;
import java.util.List;

/**
 * AuditLogRepository 领域仓库端口（实现位于基础设施持久层）。
 * 审计日志持久化仓库：封装审计写入与平台/租户范围分页查询。
 */
public interface AuditLogRepository {

    public void insert(AuditLogEntry entry);

    public PageResult<AuditView> page(AuditLogQuery query);

}
