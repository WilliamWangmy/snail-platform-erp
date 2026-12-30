package com.snail.erp.common.application.file;

/**
 * 文件对象状态常量：INIT → AVAILABLE/REJECTED → DELETED。
 */
public final class FileStatus {

    /** 已初始化，等待上传与完成确认。 */
    public static final String INIT = "INIT";
    /** 内容校验通过，可绑定与下载。 */
    public static final String AVAILABLE = "AVAILABLE";
    /** 完成确认校验失败。 */
    public static final String REJECTED = "REJECTED";
    /** 已软删除，等待清理任务物理删除对象。 */
    public static final String DELETED = "DELETED";

    /** 常量类禁止实例化。 */
    private FileStatus() {
    }
}
