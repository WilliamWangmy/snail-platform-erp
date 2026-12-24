package com.snail.platform.framework.bootstrap.deployment;

import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeploymentTransportPlanTest {

    /** 待校验的部署配置。 */
    private final SnailDeploymentProperties properties = new SnailDeploymentProperties();

    /** 属性校验器同时负责生成唯一调用计划。 */
    private final DeploymentPropertiesValidator validator = new DeploymentPropertiesValidator();

    /** 本地模式不要求超时、地址或发现配置，并忽略未生效的远程字段。 */
    @Test
    void shouldBuildLocalPlanWithoutRemoteRequirements() {
        SnailDeploymentProperties.ServiceTransport service = service(null, "not-a-uri", null, null);
        properties.getTransport().setServices(Map.of("inventory", service));

        EffectiveTransportPlan plan = validator.validateAndPlan(properties);

        assertThat(plan.require("inventory")).isEqualTo(EffectiveServicePlan.local("inventory"));
        assertThat(plan.require("inventory").mode()).isEqualTo(TransportMode.LOCAL);
        assertThat(plan.require("inventory").baseUri()).isNull();
    }

    /** 服务级空模式继承默认 direct，缺失的超时和继承后的地址仍须校验。 */
    @Test
    void shouldValidateInheritedDirectPlan() {
        properties.getTransport().setDefault("direct");
        properties.getTransport().setServices(Map.of("order",
                service(null, "https://orders.example.test/api/", Duration.ofMillis(200), Duration.ofSeconds(2))));

        EffectiveServicePlan plan = validator.validateAndPlan(properties).require("order");

        assertThat(plan.mode()).isEqualTo(TransportMode.DIRECT);
        assertThat(plan.baseUri()).isEqualTo(URI.create("https://orders.example.test/api/"));
        assertThat(plan.connectTimeout()).isEqualTo(Duration.ofMillis(200));
        assertThat(plan.responseTimeout()).isEqualTo(Duration.ofSeconds(2));
    }

    /** direct 缺少任一积极超时均在创建计划时失败。 */
    @Test
    void shouldRejectMissingOrNonPositiveDirectTimeouts() {
        properties.getTransport().setServices(Map.of("order",
                service("direct", "http://127.0.0.1:18080", null, Duration.ofSeconds(1))));
        assertThatThrownBy(() -> validator.validate(properties)).hasMessageContaining("connect-timeout");

        properties.getTransport().setServices(Map.of("order",
                service("direct", "http://127.0.0.1:18080", Duration.ZERO, Duration.ofSeconds(1))));
        assertThatThrownBy(() -> validator.validate(properties)).hasMessageContaining("connect-timeout");

        properties.getTransport().setServices(Map.of("order",
                service("direct", "http://127.0.0.1:18080", Duration.ofSeconds(1), Duration.ofSeconds(-1))));
        assertThatThrownBy(() -> validator.validate(properties)).hasMessageContaining("response-timeout");
    }

    /** direct 地址只能是带主机、无凭据和查询片段的绝对 HTTP(S) 地址。 */
    @Test
    void shouldRejectUnsafeOrMalformedDirectAddresses() {
        for (String address : new String[] {
                "", "orders.example.test", "ftp://orders.example.test", "http:///missing-host",
                "http://user:secret@orders.example.test", "http://orders.example.test?token=x",
                "http://orders.example.test/#fragment", "http://orders.example.test:0"}) {
            properties.getTransport().setServices(Map.of("order",
                    service("direct", address, Duration.ofSeconds(1), Duration.ofSeconds(1))));
            assertThatThrownBy(() -> validator.validate(properties))
                    .as("address %s", address)
                    .hasMessageContaining("snail.transport.services.order.url");
        }
    }

    /** nacos 的有效模式必须有完整发现配置；其他服务为 LOCAL 时仍允许多余发现字段。 */
    @Test
    void shouldRequireCompleteDiscoveryOnlyForEffectiveNacosService() {
        properties.getTransport().setServices(Map.of("stock",
                service("nacos", null, Duration.ofSeconds(1), Duration.ofSeconds(1))));
        assertThatThrownBy(() -> validator.validate(properties)).hasMessageContaining("discovery.enabled is false");

        properties.getTransport().getDiscovery().setEnabled(true);
        properties.getTransport().getDiscovery().setProvider("nacos");
        assertThatThrownBy(() -> validator.validate(properties)).hasMessageContaining("discovery.server-addr is required");

        properties.getTransport().getDiscovery().setServerAddr("127.0.0.1:8848");
        assertThat(validator.validateAndPlan(properties).require("stock").mode()).isEqualTo(TransportMode.NACOS);
    }

    /** 非法默认模式或服务模式必须定位到对应配置键。 */
    @Test
    void shouldRejectInvalidModesWithConfigurationKey() {
        properties.getTransport().setDefault("feign");
        assertThatThrownBy(() -> validator.validate(properties)).hasMessageContaining("snail.transport.default");

        properties.getTransport().setDefault("local");
        properties.getTransport().setServices(Map.of("stock",
                service("grpc", null, Duration.ofSeconds(1), Duration.ofSeconds(1))));
        assertThatThrownBy(() -> validator.validate(properties)).hasMessageContaining("snail.transport.services.stock.mode");
    }

    /** 计划副本不可被调用方改写或移除。 */
    @Test
    void shouldExposeReadOnlyPlanSnapshot() {
        Map<String, SnailDeploymentProperties.ServiceTransport> source = new LinkedHashMap<>();
        source.put("inventory", service(null, null, null, null));
        properties.getTransport().setServices(source);
        EffectiveTransportPlan plan = validator.validateAndPlan(properties);

        source.clear();

        assertThat(plan.services()).containsOnlyKeys("inventory");
        assertThatThrownBy(() -> plan.services().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    /**
     * 创建服务调用配置。
     *
     * @param mode 服务级模式
     * @param url 直连地址
     * @param connectTimeout 连接超时
     * @param responseTimeout 响应超时
     * @return 服务配置
     */
    private static SnailDeploymentProperties.ServiceTransport service(
            String mode, String url, Duration connectTimeout, Duration responseTimeout) {
        SnailDeploymentProperties.ServiceTransport service = new SnailDeploymentProperties.ServiceTransport();
        service.setMode(mode);
        service.setUrl(url);
        service.setConnectTimeout(connectTimeout);
        service.setResponseTimeout(responseTimeout);
        return service;
    }
}
