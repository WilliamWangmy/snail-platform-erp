package com.snail.platform.framework.remote;

/**
 * 服务调用模式：单体本地调用、地址直连、Nacos 服务发现。
 */
public enum RemoteMode {
    LOCAL,
    DIRECT,
    NACOS
}
