package com.snail.erp.approval.application;

import java.sql.Timestamp;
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

    private final ApprovalJdbc store;

    public ApprovalTemplateSeeder(ApprovalJdbc store) {
        this.store = store;
    }

    @Override
    public void run(ApplicationArguments args) {
        seed("general_approval", "通用审批", "通用", "单节点通用审批模板");
        seed("expense_claim", "费用报销", "财务", "费用报销两级审批模板");
        seed("leave_request", "请假申请", "人事", "请假申请审批模板");
    }

    private void seed(String key, String name, String category, String description) {
        Long exists = store.jdbc().queryForObject(
                "SELECT COUNT(*) FROM erp_approval_template WHERE tenant_id = 0 AND template_key = ?", Long.class, key);
        if (exists != null && exists > 0) {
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
        store.jdbc().update(
                "INSERT INTO erp_approval_template (id, tenant_id, template_key, name, category, description, bpmn_xml, "
                        + "status, version_no, created_at, updated_at, deleted) VALUES (?, 0, ?, ?, ?, ?, ?, 'ACTIVE', 1, ?, ?, 0)",
                ApprovalIds.next(), key, name, category, description, xml, Timestamp.valueOf(now), Timestamp.valueOf(now));
    }
}
