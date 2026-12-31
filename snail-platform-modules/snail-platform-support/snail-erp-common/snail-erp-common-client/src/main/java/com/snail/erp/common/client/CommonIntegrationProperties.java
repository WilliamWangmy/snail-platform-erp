package com.snail.erp.common.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * common 业务 API 的客户端集成配置。
 *
 * <p>LOCAL 直接调用嵌入的 common 应用服务；URL 直接调用固定地址；SERVICE_NAME
 * 交给 Spring Cloud LoadBalancer/服务发现按服务名解析。租户与操作人来自透传的
 * 认证上下文，不在配置中保存。</p>
 */
@ConfigurationProperties(prefix = "snail.common.integration")
public class CommonIntegrationProperties {

    /** 客户端模式，默认本地调用。 */
    private Mode mode = Mode.LOCAL;

    /** URL 模式下的 common 服务根地址，例如 http://common-service:8080。 */
    private String url;

    /** SERVICE_NAME 模式下的 common 服务注册名。 */
    private String serviceName = "snail-erp-common";

    /** 建立连接超时（毫秒）。 */
    private int connectTimeoutMs = 2000;

    /** 读取响应超时（毫秒）。 */
    private int readTimeoutMs = 5000;

    /** 客户端集成模式。 */
    public enum Mode {
        /** 同进程本地调用。 */
        LOCAL,
        /** 固定 URL 直连。 */
        URL,
        /** 服务注册名 + 负载均衡。 */
        SERVICE_NAME
    }

    public Mode getMode() {
        return mode;
    }

    public void setMode(Mode mode) {
        this.mode = mode;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getServiceName() {
        return serviceName;
    }

    public void setServiceName(String serviceName) {
        this.serviceName = serviceName;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }
}
