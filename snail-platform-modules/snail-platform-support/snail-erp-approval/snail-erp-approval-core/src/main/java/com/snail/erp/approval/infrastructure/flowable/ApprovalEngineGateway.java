package com.snail.erp.approval.infrastructure.flowable;

import com.snail.erp.approval.application.ApprovalModule;
import com.snail.platform.framework.data.datasource.ModuleDataAccess;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.flowable.engine.HistoryService;
import org.flowable.engine.ManagementService;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.ProcessMigrationService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.history.HistoricActivityInstance;
import org.flowable.engine.history.HistoricProcessInstance;
import org.flowable.engine.repository.Deployment;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.migration.ProcessInstanceMigrationBuilder;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Flowable 引擎网关：业务层访问引擎的唯一入口，不暴露引擎实体。 */
@Component
public class ApprovalEngineGateway {

    private final ApprovalEngineHolder engineHolder;
    private final JdbcTemplate jdbcTemplate;

    public ApprovalEngineGateway(ApprovalEngineHolder engineHolder, ModuleDataSourceRegistry registry) {
        this.engineHolder = engineHolder;
        ModuleDataAccess access = registry.require(ApprovalModule.MODULE_ID);
        this.jdbcTemplate = access.jdbcTemplate();
    }

    private ProcessEngine engine() {
        return engineHolder.engine();
    }

    /** 部署 BPMN 并返回流程定义信息。 */
    public Map<String, String> deploy(long tenantId, String modelKey, String name, String xml) {
        RepositoryService repositoryService = engine().getRepositoryService();
        String resourceName = modelKey + ".bpmn20.xml";
        Deployment deployment = repositoryService.createDeployment()
                .name(name)
                .tenantId(String.valueOf(tenantId))
                .addString(resourceName, xml)
                .deploy();
        ProcessDefinition definition = repositoryService.createProcessDefinitionQuery()
                .deploymentId(deployment.getId())
                .singleResult();
        if (definition == null) {
            throw new IllegalStateException("Flowable deployment did not create a process definition");
        }
        Map<String, String> result = new LinkedHashMap<>();
        result.put("deploymentId", deployment.getId());
        result.put("processDefinitionId", definition.getId());
        result.put("processKey", definition.getKey());
        return result;
    }

    /** 按已发布流程定义发起实例。 */
    public String start(String processDefinitionId, String businessKey, Map<String, Object> variables) {
        RuntimeService runtimeService = engine().getRuntimeService();
        ProcessInstance instance = runtimeService.startProcessInstanceById(processDefinitionId, businessKey, variables);
        return instance.getId();
    }

    /** 查询实例当前活动节点 ID。 */
    public List<String> activeActivityIds(String processInstanceId) {
        return engine().getRuntimeService().getActiveActivityIds(processInstanceId);
    }

    /** 实例是否仍在运行。 */
    public boolean isRunning(String processInstanceId) {
        return engine().getRuntimeService().createProcessInstanceQuery()
                .processInstanceId(processInstanceId).singleResult() != null;
    }

    /** 当前活动任务列表（不含权限，由业务层校验）。 */
    public List<Map<String, Object>> activeTasks(String processInstanceId) {
        List<Task> tasks = engine().getTaskService().createTaskQuery()
                .processInstanceId(processInstanceId).orderByTaskCreateTime().asc().list();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Task task : tasks) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", task.getId());
            row.put("name", task.getName());
            row.put("taskDefinitionKey", task.getTaskDefinitionKey());
            row.put("assignee", task.getAssignee());
            row.put("createTime", task.getCreateTime());
            result.add(row);
        }
        return result;
    }

    /** 指定用户可以办理的待办任务。 */
    public List<Map<String, Object>> todoTasks(long tenantId, String userId, List<String> groupIds, int limit) {
        List<String> candidateTaskIds = candidateTaskIds(tenantId, userId, groupIds);
        TaskQuery query = engine().getTaskService().createTaskQuery().taskTenantId(String.valueOf(tenantId));
        query.or().taskAssignee(userId);
        if (!candidateTaskIds.isEmpty()) {
            query.taskIds(candidateTaskIds);
        }
        query.endOr();
        List<Task> tasks = query.orderByTaskCreateTime().desc().listPage(0, limit);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Task task : tasks) {
            if (result.size() >= limit) {
                break;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("taskId", task.getId());
            row.put("taskName", task.getName());
            row.put("taskDefinitionKey", task.getTaskDefinitionKey());
            row.put("processInstanceId", task.getProcessInstanceId());
            row.put("assignee", task.getAssignee());
            row.put("createTime", task.getCreateTime());
            result.add(row);
        }
        return result;
    }

    /** 指定用户是否在任务的候选人列表中。 */
    public boolean isCandidateUser(long tenantId, String taskId, String userId, List<String> groupIds) {
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM ACT_RU_IDENTITYLINK l WHERE l.TYPE_ = 'candidate' AND l.TASK_ID_ = ?"
                        + " AND (l.USER_ID_ = ?");
        List<Object> args = new ArrayList<>();
        args.add(taskId);
        args.add(userId);
        appendGroupFilter(sql, args, groupIds);
        sql.append(")");
        Long count = jdbcTemplate.queryForObject(
                sql.toString(), Long.class, args.toArray());
        return count != null && count > 0;
    }

    /** 任务的候选主体：直接候选用户与候选组（角色 ID 或角色编码）。 */
    public Map<String, List<String>> candidateIdentities(String taskId) {
        List<String> users = jdbcTemplate.queryForList(
                "SELECT USER_ID_ FROM ACT_RU_IDENTITYLINK WHERE TYPE_ = 'candidate' AND TASK_ID_ = ? "
                        + "AND USER_ID_ IS NOT NULL", String.class, taskId);
        List<String> groups = jdbcTemplate.queryForList(
                "SELECT GROUP_ID_ FROM ACT_RU_IDENTITYLINK WHERE TYPE_ = 'candidate' AND TASK_ID_ = ? "
                        + "AND GROUP_ID_ IS NOT NULL", String.class, taskId);
        Map<String, List<String>> result = new LinkedHashMap<>();
        result.put("users", users);
        result.put("groups", groups);
        return result;
    }

    /** 任务是否存在候选人（用户或候选组），用于空审批人策略判断。 */
    public boolean hasCandidate(String taskId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ACT_RU_IDENTITYLINK WHERE TYPE_ = 'candidate' AND TASK_ID_ = ? "
                        + "AND (USER_ID_ IS NOT NULL OR GROUP_ID_ IS NOT NULL)", Long.class, taskId);
        return count != null && count > 0;
    }

    /** 当前流程变量（只读快照，供自动审批条件求值）。 */
    public Map<String, Object> variables(String processInstanceId) {
        return engine().getRuntimeService().getVariables(processInstanceId);
    }

    private List<String> candidateTaskIds(long tenantId, String userId, List<String> groupIds) {
        StringBuilder sql = new StringBuilder(
                "SELECT DISTINCT l.TASK_ID_ FROM ACT_RU_IDENTITYLINK l "
                        + "JOIN ACT_RU_TASK t ON t.ID_ = l.TASK_ID_ "
                        + "WHERE l.TYPE_ = 'candidate' AND t.TENANT_ID_ = ? AND (l.USER_ID_ = ?");
        List<Object> args = new ArrayList<>();
        args.add(String.valueOf(tenantId));
        args.add(userId);
        appendGroupFilter(sql, args, groupIds);
        sql.append(")");
        return jdbcTemplate.queryForList(sql.toString(), String.class, args.toArray());
    }

    private void appendGroupFilter(StringBuilder sql, List<Object> args, List<String> groupIds) {
        if (groupIds == null || groupIds.isEmpty()) {
            return;
        }
        sql.append(" OR l.GROUP_ID_ IN (");
        for (int i = 0; i < groupIds.size(); i++) {
            sql.append(i == 0 ? "?" : ",?");
            args.add(groupIds.get(i));
        }
        sql.append(")");
    }

    /** 查询引擎任务。 */
    public Map<String, Object> findTask(String taskId) {
        Task task = engine().getTaskService().createTaskQuery().taskId(taskId).singleResult();
        if (task == null) {
            return null;
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("taskId", task.getId());
        row.put("taskName", task.getName());
        row.put("taskDefinitionKey", task.getTaskDefinitionKey());
        row.put("processInstanceId", task.getProcessInstanceId());
        row.put("assignee", task.getAssignee());
        return row;
    }

    /** 签收任务。 */
    public void claim(String taskId, String userId) {
        engine().getTaskService().claim(taskId, userId);
    }

    /** 释放任务。 */
    public void unclaim(String taskId) {
        engine().getTaskService().unclaim(taskId);
    }

    /** 添加任务意见。 */
    public void addComment(String taskId, String processInstanceId, String message) {
        engine().getTaskService().addComment(taskId, processInstanceId, message);
    }

    /** 完成任务。 */
    public void complete(String taskId, Map<String, Object> variables) {
        engine().getTaskService().complete(taskId, variables);
    }

    /** 转办/改派任务办理人。 */
    public void setAssignee(String taskId, String userId) {
        engine().getTaskService().setAssignee(taskId, userId);
    }

    /** 委派任务。 */
    public void delegateTask(String taskId, String userId) {
        engine().getTaskService().delegateTask(taskId, userId);
    }

    /** 被委派人处理完毕，退回委派人。 */
    public void resolveTask(String taskId) {
        engine().getTaskService().resolveTask(taskId);
    }

    /** 将流程状态从当前节点移动到目标节点，用于退回或定向流转。 */
    public void moveActivity(String processInstanceId, String fromActivityId, String toActivityId) {
        engine().getRuntimeService().createChangeActivityStateBuilder()
                .processInstanceId(processInstanceId)
                .moveActivityIdTo(fromActivityId, toActivityId)
                .changeState();
    }

    /** 挂起流程定义，在途实例同时挂起。 */
    public void suspendProcessDefinition(String processDefinitionId) {
        engine().getRepositoryService().suspendProcessDefinitionById(processDefinitionId, true, null);
    }

    /** 激活流程定义及其在途实例。 */
    public void activateProcessDefinition(String processDefinitionId) {
        engine().getRepositoryService().activateProcessDefinitionById(processDefinitionId, true, null);
    }

    /** 删除运行中的流程实例。 */
    public void deleteProcessInstance(String processInstanceId, String reason) {
        engine().getRuntimeService().deleteProcessInstance(processInstanceId, reason);
    }

    /** 设置流程变量。 */
    public void setVariable(String processInstanceId, String name, Object value) {
        engine().getRuntimeService().setVariable(processInstanceId, name, value);
    }

    /** 流程轨迹：历史活动节点。 */
    public List<Map<String, Object>> historicActivities(String processInstanceId) {
        HistoryService historyService = engine().getHistoryService();
        List<HistoricActivityInstance> activities = historyService.createHistoricActivityInstanceQuery()
                .processInstanceId(processInstanceId).orderByHistoricActivityInstanceStartTime().asc().list();
        List<Map<String, Object>> result = new ArrayList<>();
        for (HistoricActivityInstance activity : activities) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", activity.getId());
            row.put("activityId", activity.getActivityId());
            row.put("activityName", activity.getActivityName());
            row.put("activityType", activity.getActivityType());
            row.put("assignee", activity.getAssignee());
            row.put("startTime", activity.getStartTime());
            row.put("endTime", activity.getEndTime());
            result.add(row);
        }
        return result;
    }

    /** 实例是否已结束，以及引擎记录的结束时间。 */
    public Map<String, Object> processSummary(String processInstanceId) {
        HistoricProcessInstance historic = engine().getHistoryService()
                .createHistoricProcessInstanceQuery().processInstanceId(processInstanceId).singleResult();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("exists", historic != null);
        if (historic != null) {
            result.put("ended", historic.getEndTime() != null);
            result.put("endTime", historic.getEndTime());
            result.put("processDefinitionId", historic.getProcessDefinitionId());
        }
        return result;
    }

    /** 校验运行实例能否迁移到目标流程定义，返回引擎校验消息。 */
    public List<String> validateMigration(String processInstanceId, String targetProcessDefinitionId) {
        ProcessInstanceMigrationBuilder builder = migrationBuilder(targetProcessDefinitionId);
        return builder.validateMigration(processInstanceId).getValidationMessages();
    }

    /** 执行 Flowable 运行实例版本迁移。 */
    public void migrate(String processInstanceId, String targetProcessDefinitionId) {
        migrationBuilder(targetProcessDefinitionId).migrate(processInstanceId);
    }

    private ProcessInstanceMigrationBuilder migrationBuilder(String targetProcessDefinitionId) {
        ProcessMigrationService migrationService = engine().getProcessMigrationService();
        return migrationService.createProcessInstanceMigrationBuilder()
                .migrateToProcessDefinition(targetProcessDefinitionId);
    }

    /** 定时作业列表（只读原始列，转驼峰）。 */
    public List<Map<String, Object>> timerJobs(long tenantId) {
        return jdbcTemplate.queryForList(
                "SELECT ID_ AS id, PROCESS_INSTANCE_ID_ AS processInstanceId, RETRIES_ AS retries, "
                        + "EXCEPTION_MSG_ AS errorMessage, DUEDATE_ AS dueDate, HANDLER_TYPE_ AS handlerType "
                        + "FROM ACT_RU_TIMER_JOB WHERE TENANT_ID_ = ? ORDER BY DUEDATE_ ASC LIMIT 200",
                String.valueOf(tenantId));
    }

    /** 死信作业列表（Flowable 死信表无 RETRIES_ 列，统一返回 0）。 */
    public List<Map<String, Object>> deadLetterJobs(long tenantId) {
        return jdbcTemplate.queryForList(
                "SELECT ID_ AS id, PROCESS_INSTANCE_ID_ AS processInstanceId, 0 AS retries, "
                        + "EXCEPTION_MSG_ AS errorMessage, DUEDATE_ AS dueDate FROM ACT_RU_DEADLETTER_JOB "
                        + "WHERE TENANT_ID_ = ? ORDER BY DUEDATE_ ASC LIMIT 200", String.valueOf(tenantId));
    }

    /** 将定时作业转为可执行作业。 */
    public boolean retryTimerJob(long tenantId, String jobId) {
        if (!jobBelongsTo("ACT_RU_TIMER_JOB", tenantId, jobId)) {
            return false;
        }
        ManagementService managementService = engine().getManagementService();
        return managementService.moveTimerToExecutableJob(jobId) != null;
    }

    /** 将死信作业移回可执行作业。 */
    public boolean retryDeadLetterJob(long tenantId, String jobId) {
        if (!jobBelongsTo("ACT_RU_DEADLETTER_JOB", tenantId, jobId)) {
            return false;
        }
        ManagementService managementService = engine().getManagementService();
        return managementService.moveDeadLetterJobToExecutableJob(jobId, 3) != null;
    }

    private boolean jobBelongsTo(String table, long tenantId, String jobId) {
        if (!Set.of("ACT_RU_TIMER_JOB", "ACT_RU_DEADLETTER_JOB").contains(table)) {
            return false;
        }
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE ID_ = ? AND TENANT_ID_ = ?",
                Long.class, jobId, String.valueOf(tenantId));
        return count != null && count > 0;
    }
}
