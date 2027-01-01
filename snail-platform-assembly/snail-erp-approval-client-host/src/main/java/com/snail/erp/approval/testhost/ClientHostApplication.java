package com.snail.erp.approval.testhost;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 审批统一客户端测试宿主：仅引入 approval-api + approval-client，不引入审批 starter/Flowable。
 * 通过 snail.approval.integration.mode 在 URL / SERVICE_NAME 间切换。
 */
@SpringBootApplication
public class ClientHostApplication {

    public static void main(String[] args) {
        SpringApplication.run(ClientHostApplication.class, args);
    }
}
