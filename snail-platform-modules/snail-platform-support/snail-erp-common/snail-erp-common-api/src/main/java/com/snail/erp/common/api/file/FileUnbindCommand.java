package com.snail.erp.common.api.file;

/**
 * 精确解除一条业务与文件绑定关系的命令。
 *
 * @param fileId 文件对象 ID
 * @param bizType 业务类型稳定编码
 * @param bizId 业务对象 ID 字符串
 * @param usageType 用途编码；空时使用 ATTACHMENT
 */
public record FileUnbindCommand(Long fileId, String bizType, String bizId, String usageType) {
}
