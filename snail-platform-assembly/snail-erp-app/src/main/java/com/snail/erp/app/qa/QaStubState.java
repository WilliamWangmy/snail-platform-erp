package com.snail.erp.app.qa;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/** QA 桩运行态：记录服务任务调用、事件投递与内部集成端点访问，供 TC-078/084~086 取证。 */
public class QaStubState {

    private final List<Map<String, Object>> handlerInvocations = new CopyOnWriteArrayList<>();
    private final List<Map<String, Object>> deliveredEvents = new CopyOnWriteArrayList<>();
    private final List<Map<String, Object>> integrationHits = new CopyOnWriteArrayList<>();
    private final AtomicInteger deliveryFailuresRemaining = new AtomicInteger(0);

    public List<Map<String, Object>> handlerInvocations() {
        return List.copyOf(handlerInvocations);
    }

    public void recordHandlerInvocation(Map<String, Object> invocation) {
        handlerInvocations.add(invocation);
    }

    public List<Map<String, Object>> deliveredEvents() {
        return List.copyOf(deliveredEvents);
    }

    public void recordDeliveredEvent(Map<String, Object> event) {
        deliveredEvents.add(event);
    }

    public List<Map<String, Object>> integrationHits() {
        return List.copyOf(integrationHits);
    }

    public void recordIntegrationHit(Map<String, Object> hit) {
        integrationHits.add(hit);
    }

    public void failNextDeliveries(int times) {
        deliveryFailuresRemaining.set(Math.max(times, 0));
    }

    /** 返回本次是否应模拟投递失败。 */
    public boolean consumeDeliveryFailure() {
        while (true) {
            int remaining = deliveryFailuresRemaining.get();
            if (remaining <= 0) {
                return false;
            }
            if (deliveryFailuresRemaining.compareAndSet(remaining, remaining - 1)) {
                return true;
            }
        }
    }

    public void reset() {
        handlerInvocations.clear();
        deliveredEvents.clear();
        integrationHits.clear();
        deliveryFailuresRemaining.set(0);
    }
}
