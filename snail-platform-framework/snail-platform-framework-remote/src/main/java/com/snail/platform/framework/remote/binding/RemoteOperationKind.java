package com.snail.platform.framework.remote.binding;

/**
 * 远程操作语义；命令不得因 HTTP 方法为 GET 而被当作查询重试。
 */
public enum RemoteOperationKind {

    /** 有明确只读语义的查询。 */
    QUERY,

    /** 可能改变远端状态的命令。 */
    COMMAND
}
