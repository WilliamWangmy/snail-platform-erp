package com.snail.erp.app.qa;

import com.snail.erp.approval.api.client.ApprovalClient;
import com.snail.erp.approval.api.client.ApprovalStartCommand;
import com.snail.erp.approval.api.client.ApprovalStartResult;
import com.snail.erp.approval.api.client.ApprovalStatusView;
import com.snail.erp.approval.api.client.ApprovalTerminateCommand;
import com.snail.erp.approval.api.client.ApprovalWithdrawCommand;
import com.snail.erp.approval.client.ApprovalServiceNameFeignClient;
import com.snail.erp.approval.client.ApprovalUrlFeignClient;
import com.snail.erp.approval.infrastructure.client.ApprovalLocalClientAdapter;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.RequiresPermission;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** QA 桩诊断与业务宿主代理端点（仅 qa profile）。 */
@RestController
@Profile("qa")
@RequestMapping("/api/qa/stubs")
@RequiresPermission("approval:admin:audit")
public class QaStubController {

    private final QaStubState state;
    private final ApprovalClient approvalClient;
    private final ListableBeanFactory beanFactory;
    private final Environment environment;

    public QaStubController(QaStubState state, ApprovalClient approvalClient,
                            ListableBeanFactory beanFactory, Environment environment) {
        this.state = state;
        this.approvalClient = approvalClient;
        this.beanFactory = beanFactory;
        this.environment = environment;
    }

    // ---------- 服务任务与事件投递桩（TC-078）----------

    @GetMapping("/handler/qa.echo/invocations")
    public ApiResponse<Object> handlerInvocations() {
        return ApiResponse.success(state.handlerInvocations());
    }

    @PostMapping("/delivery/fail")
    public ApiResponse<Object> failDeliveries(@RequestParam(defaultValue = "1") int times) {
        state.failNextDeliveries(times);
        return ApiResponse.success(Map.of("failNextDeliveries", times));
    }

    @GetMapping("/delivery/events")
    public ApiResponse<Object> deliveredEvents() {
        return ApiResponse.success(state.deliveredEvents());
    }

    @GetMapping("/integration-hits")
    public ApiResponse<Object> integrationHits() {
        return ApiResponse.success(state.integrationHits());
    }

    @PostMapping("/reset")
    public ApiResponse<Object> reset() {
        state.reset();
        return ApiResponse.success(Map.of("reset", true));
    }

    // ---------- 统一客户端诊断与宿主代理（TC-086）----------

    @GetMapping("/client-info")
    public ApiResponse<Map<String, Object>> clientInfo() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("approvalClientClass", approvalClient.getClass().getName());
        info.put("localAdapter", approvalClient instanceof ApprovalLocalClientAdapter);
        info.put("urlFeignBeans", beanFactory.getBeanNamesForType(ApprovalUrlFeignClient.class).length);
        info.put("serviceNameFeignBeans", beanFactory.getBeanNamesForType(ApprovalServiceNameFeignClient.class).length);
        info.put("approvalClientBeans", beanFactory.getBeanNamesForType(ApprovalClient.class).length);
        info.put("mode", environment.getProperty("snail.approval.integration.mode", "(unset)"));
        info.put("url", environment.getProperty("snail.approval.integration.url", ""));
        info.put("serviceName", environment.getProperty("snail.approval.integration.service-name", ""));
        return ApiResponse.success(info);
    }

    @PostMapping("/host/approval/start")
    public ApiResponse<ApprovalStartResult> hostStart(@RequestBody ApprovalStartCommand command) {
        return ApiResponse.success(approvalClient.start(command));
    }

    @PostMapping("/host/approval/withdraw")
    public ApiResponse<ApprovalStatusView> hostWithdraw(@RequestBody ApprovalWithdrawCommand command) {
        return ApiResponse.success(approvalClient.withdraw(command));
    }

    @PostMapping("/host/approval/terminate")
    public ApiResponse<ApprovalStatusView> hostTerminate(@RequestBody ApprovalTerminateCommand command) {
        return ApiResponse.success(approvalClient.terminate(command));
    }

    @GetMapping("/host/approval/status/{instanceId}")
    public ApiResponse<ApprovalStatusView> hostStatus(@PathVariable String instanceId) {
        return ApiResponse.success(approvalClient.status(instanceId));
    }
}
