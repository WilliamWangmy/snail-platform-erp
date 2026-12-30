package com.snail.erp.common.api.file;

/**
 * 将可用文件绑定到业务对象的命令；租户从当前上下文取得。
 *
 * @param fileId 文件对象 ID
 * @param bizType 业务类型稳定编码
 * @param bizId 业务对象 ID 字符串
 * @param usageType 用途编码；空时使用 ATTACHMENT
 */
public record FileBindCommand(Long fileId, String bizType, String bizId, String usageType) {
}
