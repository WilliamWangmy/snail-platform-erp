package com.snail.erp.approval.testhost;

import com.snail.erp.approval.api.client.ApprovalClient;
import com.snail.erp.approval.api.client.ApprovalStartCommand;
import com.snail.erp.approval.api.client.ApprovalStartResult;
import com.snail.erp.approval.api.client.ApprovalStatusView;
import com.snail.erp.approval.api.client.ApprovalTerminateCommand;
import com.snail.erp.approval.api.client.ApprovalWithdrawCommand;
import com.snail.erp.approval.client.ApprovalServiceNameFeignClient;
import com.snail.erp.approval.client.ApprovalUrlFeignClient;
import com.snail.platform.framework.core.response.ApiResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 测试宿主控制器：在当前 HTTP 请求线程内调用 ApprovalClient，认证头由客户端透传。 */
@RestController
@RequestMapping("/api/host/approval")
public class ClientHostController {

    private final ApprovalClient approvalClient;
    private final ListableBeanFactory beanFactory;
    private final Environment environment;

    public ClientHostController(ApprovalClient approvalClient, ListableBeanFactory beanFactory,
                                Environment environment) {
        this.approvalClient = approvalClient;
        this.beanFactory = beanFactory;
        this.environment = environment;
    }

    @GetMapping("/client-info")
    public ApiResponse<Map<String, Object>> clientInfo() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("approvalClientClass", approvalClient.getClass().getName());
        info.put("beanName", beanFactory.getBeanNamesForType(ApprovalClient.class).length > 0
                ? String.join(",", beanFactory.getBeanNamesForType(ApprovalClient.class)) : null);
        info.put("approvalClientBeans", beanFactory.getBeanNamesForType(ApprovalClient.class).length);
        info.put("urlFeignBeans", beanFactory.getBeanNamesForType(ApprovalUrlFeignClient.class).length);
        info.put("serviceNameFeignBeans", beanFactory.getBeanNamesForType(ApprovalServiceNameFeignClient.class).length);
        info.put("mode", environment.getProperty("snail.approval.integration.mode", "(unset)"));
        info.put("url", environment.getProperty("snail.approval.integration.url", ""));
        info.put("serviceName", environment.getProperty("snail.approval.integration.service-name", ""));
        return ApiResponse.success(info);
    }

    @PostMapping("/start")
    public ApiResponse<ApprovalStartResult> start(@RequestBody ApprovalStartCommand command) {
        return ApiResponse.success(approvalClient.start(command));
    }

    @PostMapping("/withdraw")
    public ApiResponse<ApprovalStatusView> withdraw(@RequestBody ApprovalWithdrawCommand command) {
        return ApiResponse.success(approvalClient.withdraw(command));
    }

    @PostMapping("/terminate")
    public ApiResponse<ApprovalStatusView> terminate(@RequestBody ApprovalTerminateCommand command) {
        return ApiResponse.success(approvalClient.terminate(command));
    }

    @GetMapping("/status/{instanceId}")
    public ApiResponse<ApprovalStatusView> status(@PathVariable String instanceId) {
        return ApiResponse.success(approvalClient.status(instanceId));
    }
}
