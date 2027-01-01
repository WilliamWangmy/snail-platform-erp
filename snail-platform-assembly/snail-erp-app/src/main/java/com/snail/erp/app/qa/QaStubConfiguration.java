package com.snail.erp.app.qa;

import com.snail.erp.approval.api.event.ApprovalEvent;
import com.snail.erp.approval.api.spi.ApprovalEventDeliveryPort;
import com.snail.erp.approval.api.spi.ApprovalServiceHandler;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * QA 测试桩装配（仅 qa profile 生效）：注册业务服务任务处理器 qa.echo 与可控失败的
 * 事件投递端口，用于验证 TC-078 服务任务/Outbox 与对外投递隔离。
 */
@Configuration
@Profile("qa")
public class QaStubConfiguration {

    @Bean
    public QaStubState qaStubState() {
        return new QaStubState();
    }

    @Bean
    public ApprovalServiceHandler qaEchoServiceHandler(QaStubState state) {
        return new ApprovalServiceHandler() {
            @Override
            public String handlerKey() {
                return "qa.echo";
            }

            @Override
            public Map<String, Object> handle(Long tenantId, String instanceId, Map<String, Object> variables) {
                Map<String, Object> invocation = new LinkedHashMap<>();
                invocation.put("handlerKey", "qa.echo");
                invocation.put("tenantId", tenantId);
                invocation.put("instanceId", instanceId);
                invocation.put("variables", new LinkedHashMap<>(variables));
                invocation.put("time", Instant.now().toString());
                state.recordHandlerInvocation(invocation);
                return Map.of("qaEchoResult", "OK");
            }
        };
    }

    @Bean
    public ApprovalEventDeliveryPort qaEventDeliveryPort(QaStubState state) {
        return new ApprovalEventDeliveryPort() {
            @Override
            public void deliver(ApprovalEvent event) {
                if (state.consumeDeliveryFailure()) {
                    throw new IllegalStateException("QA simulated delivery failure");
                }
                Map<String, Object> record = new LinkedHashMap<>();
                record.put("eventId", event.eventId());
                record.put("tenantId", event.tenantId());
                record.put("instanceId", event.instanceId());
                record.put("businessType", event.businessType());
                record.put("businessKey", event.businessKey());
                record.put("outcome", event.outcome() == null ? null : event.outcome().name());
                record.put("version", event.version());
                record.put("traceId", event.traceId());
                record.put("deliveredAt", Instant.now().toString());
                state.recordDeliveredEvent(record);
            }
        };
    }
}
