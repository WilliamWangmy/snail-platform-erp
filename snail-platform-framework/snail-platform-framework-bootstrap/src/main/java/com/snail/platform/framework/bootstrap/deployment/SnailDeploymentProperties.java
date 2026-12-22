package com.snail.platform.framework.bootstrap.deployment;

import java.util.ArrayList;
import java.util.List;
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
 *   event:
 *     mode: outbox-local                # 事件模式：outbox-local / mq
 *   gateway:
 *     provider: nginx                   # 网关形态：nginx / apisix / none
 * </pre>
 */
@ConfigurationProperties(prefix = "snail")
public class SnailDeploymentProperties {

    /** 部署单元配置（snail.deployment.*）：部署名称与启用模块清单。 */
    private Deployment deployment = new Deployment();

    /** 服务调用配置（snail.transport.*）：本地 Facade 与远程调用的模式选择。 */
    private Transport transport = new Transport();

    /** 事件配置（snail.event.*）：本地 Outbox 与消息中间件的模式选择。 */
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

        /** 部署单元名称，用于启动日志标识当前装配组合；默认为空表示未命名部署。 */
        private String name = "";

        /** 本次装配启用的模块 id 列表，顺序即配置顺序；启动校验与装配报告以该清单为准。 */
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

        /** 默认调用模式：local（进程内 Facade）、direct（Feign 地址直连）、nacos（注册中心发现）。 */
        private String defaultMode = "local";

        public String getDefault() {
            return defaultMode;
        }

        public void setDefault(String defaultMode) {
            this.defaultMode = defaultMode;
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
