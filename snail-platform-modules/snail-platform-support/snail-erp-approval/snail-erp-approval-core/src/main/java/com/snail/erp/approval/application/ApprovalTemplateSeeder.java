package com.snail.erp.approval.application;

import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalTemplateRepository;
import java.time.LocalDateTime;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** 在模块 Flyway 迁移完成后初始化系统审批模板。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApprovalTemplateSeeder implements ApplicationRunner {

    private final ApprovalTemplateRepository repository;

    public ApprovalTemplateSeeder(ApprovalTemplateRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(ApplicationArguments args) {
        seed("general_approval", "通用审批", "通用", "单节点通用审批模板");
        seed("expense_claim", "费用报销", "财务", "费用报销两级审批模板");
        seed("leave_request", "请假申请", "人事", "请假申请审批模板");
    }

    private void seed(String key, String name, String category, String description) {
        if (repository.existsByKey(0L, key)) {
            return;
        }
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<definitions xmlns=\"http://www.omg.org/spec/BPMN/20100524/MODEL\" "
                + "xmlns:flowable=\"http://flowable.org/bpmn\" targetNamespace=\"http://snail.com/approval\">"
                + "<process id=\"" + key + "\" name=\"" + name + "\" isExecutable=\"true\">"
                + "<startEvent id=\"start\"/>"
                + "<userTask id=\"approve\" name=\"审批\" flowable:assignee=\"${initiator}\"/>"
                + "<endEvent id=\"end\"/>"
                + "<sequenceFlow id=\"f1\" sourceRef=\"start\" targetRef=\"approve\"/>"
                + "<sequenceFlow id=\"f2\" sourceRef=\"approve\" targetRef=\"end\"/>"
                + "</process></definitions>";
        LocalDateTime now = LocalDateTime.now();
        repository.insertSystem(ApprovalIds.next(), key, name, category, description, xml, now);
    }
}
