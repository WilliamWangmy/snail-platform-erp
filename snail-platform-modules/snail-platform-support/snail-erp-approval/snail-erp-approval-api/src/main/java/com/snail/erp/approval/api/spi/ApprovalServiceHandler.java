package com.snail.erp.approval.api.spi;

import java.util.Map;

/** 受控服务任务处理器，BPMN 只能引用已登记 handlerKey。 */
public interface ApprovalServiceHandler {

    /** 处理器 key。 */
    String handlerKey();

    /** 执行处理器，返回流程变量增量。 */
    Map<String, Object> handle(Long tenantId, String instanceId, Map<String, Object> variables);
}
