package com.snail.erp.common.application.file;

import org.springframework.stereotype.Service;

/**
 * 文件清理服务：供定时任务或运维触发过期上传会话、驳回记录与已删除对象的基础清理。
 */
@Service
public class FileCleanupService {

    /** 文件应用服务。 */
    private final FileApplicationService fileApplicationService;

    /**
     * 构造文件清理服务。
     *
     * @param fileApplicationService 文件应用服务
     */
    public FileCleanupService(FileApplicationService fileApplicationService) {
        this.fileApplicationService = fileApplicationService;
    }

    /**
     * 清理当前租户的文件记录与对象。
     *
     * @return 本轮处理的记录数
     */
    public int cleanup() {
        return fileApplicationService.cleanup();
    }

    /**
     * 清理指定租户的文件记录与对象。
     *
     * @param tenantId 租户 ID
     * @return 本轮处理的记录数
     */
    public int cleanup(long tenantId) {
        return fileApplicationService.cleanup(tenantId);
    }
}
