package com.snail.platform.framework.bootstrap.deployment;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 平台部署装配配置，绑定 application.yml 中 snail.* 前缀下的部署相关配置项。
 *
 * <p>配置结构与各装配应用（Assembly）的 application.yml 一一对应，例如：</p>
 * <pre>
 * snail:
 *   deployment:
 *     name: snail-erp-app              # 本次部署单元名称
 *     modules:                          # 本次装配启用的模块 id 列表
 *       - snail-erp-sales
 *       - snail-erp-purchase
 *   transport:
 *     default: local                    # 服务调用模式：local / direct / nacos
 *     services:
 *       mdm:
 *         mode: direct
 *         url: http://mdm-service:8082
 *     discovery:
 *       enabled: false
 *       provider: nacos
 *       server-addr: nacos-registry:8848
 *   event:
 *     mode: outbox-local                # 事件模式：outbox-local / mq
 *   gateway:
 *     provider: nginx                   # 网关形态：nginx / apisix / none
 * </pre>
 */
@ConfigurationProperties(prefix = "snail")
public class SnailDeploymentProperties {

    /** 部署单元配置（snail.deployment.*）：部署名称、启用模块与元数据扫描位置。 */
    private Deployment deployment = new Deployment();

    /** 服务调用配置（snail.transport.*）：默认调用模式、按服务覆盖与服务发现。 */
    private Transport transport = new Transport();

    /** 事件配置（snail.event.*）：事件发布模式。 */
    private Event event = new Event();

    /** 网关配置（snail.gateway.*）：接入层形态选择。 */
    private Gateway gateway = new Gateway();

    public Deployment getDeployment() {
        return deployment;
    }

    public void setDeployment(Deployment deployment) {
        this.deployment = deployment;
    }

    public Transport getTransport() {
        return transport;
    }

    public void setTransport(Transport transport) {
        this.transport = transport;
    }

    public Event getEvent() {
        return event;
    }

    public void setEvent(Event event) {
        this.event = event;
    }

    public Gateway getGateway() {
        return gateway;
    }

    public void setGateway(Gateway gateway) {
        this.gateway = gateway;
    }

    /**
     * 部署单元配置项。
     */
    public static class Deployment {

        /** 部署单元名称，用于启动日志标识当前装配组合。 */
        private String name = "";

        /** 本次装配启用的模块 id 列表，顺序即配置顺序。 */
        private List<String> modules = new ArrayList<>();

        /**
         * 模块元数据资源扫描位置列表，支持 Spring 资源模式（classpath*:/...）。
         * 默认扫描各 Starter jar 内的 META-INF/snail-module.yml。
         */
        private List<String> metadataLocations = new ArrayList<>(
                List.of("classpath*:META-INF/snail-module.yml"));

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public List<String> getModules() {
            return modules;
        }

        public void setModules(List<String> modules) {
            this.modules = modules == null ? new ArrayList<>() : new ArrayList<>(modules);
        }

        public List<String> getMetadataLocations() {
            return metadataLocations;
        }

        public void setMetadataLocations(List<String> metadataLocations) {
            this.metadataLocations = metadataLocations == null
                    ? new ArrayList<>() : new ArrayList<>(metadataLocations);
        }
    }

    /**
     * 服务调用模式配置项。
     */
    public static class Transport {

        /** 默认调用模式：local（进程内 Facade）、direct（地址直连）、nacos（注册中心发现）。 */
        private String defaultMode = "local";

        /** 按依赖服务覆盖的调用配置，key 为服务标识。 */
        private Map<String, ServiceTransport> services = new LinkedHashMap<>();

        /** 服务发现配置。 */
        private Discovery discovery = new Discovery();

        public String getDefault() {
            return defaultMode;
        }

        public void setDefault(String defaultMode) {
            this.defaultMode = defaultMode;
        }

        public Map<String, ServiceTransport> getServices() {
            return services;
        }

        public void setServices(Map<String, ServiceTransport> services) {
            this.services = services == null ? new LinkedHashMap<>() : new LinkedHashMap<>(services);
        }

        public Discovery getDiscovery() {
            return discovery;
        }

        public void setDiscovery(Discovery discovery) {
            this.discovery = discovery;
        }
    }

    /**
     * 单个依赖服务的调用配置。
     */
    public static class ServiceTransport {

        /** 服务级调用模式，为空表示继承 transport.default。 */
        private String mode;

        /** direct 模式下的服务地址。 */
        private String url;

        /** 建立远程连接的最长等待时间，直连和发现模式必填。 */
        private Duration connectTimeout;

        /** 单次远程调用的响应等待时间，直连和发现模式必填。 */
        private Duration responseTimeout;

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public Duration getConnectTimeout() {
            return connectTimeout;
        }

        public void setConnectTimeout(Duration connectTimeout) {
            this.connectTimeout = connectTimeout;
        }

        public Duration getResponseTimeout() {
            return responseTimeout;
        }

        public void setResponseTimeout(Duration responseTimeout) {
            this.responseTimeout = responseTimeout;
        }
    }

    /**
     * 服务发现配置项。
     */
    public static class Discovery {

        /** 是否启用服务发现。 */
        private boolean enabled = false;

        /** 服务发现提供者，当前支持 nacos。 */
        private String provider;

        /** 服务发现地址。 */
        private String serverAddr;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public String getServerAddr() {
            return serverAddr;
        }

        public void setServerAddr(String serverAddr) {
            this.serverAddr = serverAddr;
        }
    }

    /**
     * 事件模式配置项。
     */
    public static class Event {

        /** 事件发布模式：outbox-local（本地 Outbox）、mq（RabbitMQ/RocketMQ 适配器）。 */
        private String mode = "outbox-local";

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }
    }

    /**
     * 网关形态配置项。
     */
    public static class Gateway {

        /** 网关提供者：nginx（默认轻量网关）、apisix（完整网关）、none（无网关直连）。 */
        private String provider = "none";

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }
    }
}
