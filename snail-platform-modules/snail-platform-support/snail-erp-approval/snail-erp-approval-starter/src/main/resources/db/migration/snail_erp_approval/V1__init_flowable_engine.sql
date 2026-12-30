create table ACT_GE_PROPERTY (
    NAME_ varchar(64) COMMENT '名称',
    VALUE_ varchar(300) COMMENT '值',
    REV_ integer COMMENT '乐观锁版本号',
    primary key (NAME_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 全局属性表';

create table ACT_GE_BYTEARRAY (
    ID_ varchar(64) COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    NAME_ varchar(255) COMMENT '名称',
    DEPLOYMENT_ID_ varchar(64) COMMENT '部署 ID',
    BYTES_ LONGBLOB COMMENT '二进制内容',
    GENERATED_ TINYINT COMMENT '是否自动生成',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 二进制资源表（部署资源、变量与日志大字段等）';

insert into ACT_GE_PROPERTY
values ('common.schema.version', '8.0.0.0', 1);

insert into ACT_GE_PROPERTY
values ('next.dbid', '1', 1);


create table ACT_RU_ENTITYLINK (
    ID_ varchar(64) COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    CREATE_TIME_ datetime(3) COMMENT '创建时间',
    LINK_TYPE_ varchar(255) COMMENT '关联类型',
    SCOPE_ID_ varchar(255) COMMENT '作用域 ID',
    SUB_SCOPE_ID_ varchar(255) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    SCOPE_DEFINITION_ID_ varchar(255) COMMENT '作用域定义 ID',
    PARENT_ELEMENT_ID_ varchar(255) COMMENT '父流程元素 ID',
    REF_SCOPE_ID_ varchar(255) COMMENT '引用作用域 ID',
    REF_SCOPE_TYPE_ varchar(255) COMMENT '引用作用域类型',
    REF_SCOPE_DEFINITION_ID_ varchar(255) COMMENT '引用作用域定义 ID',
    ROOT_SCOPE_ID_ varchar(255) COMMENT '根作用域 ID',
    ROOT_SCOPE_TYPE_ varchar(255) COMMENT '根作用域类型',
    HIERARCHY_TYPE_ varchar(255) COMMENT '层级类型',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 运行时实体关联表';

create index ACT_IDX_ENT_LNK_SCOPE on ACT_RU_ENTITYLINK(SCOPE_ID_, SCOPE_TYPE_, LINK_TYPE_);
create index ACT_IDX_ENT_LNK_REF_SCOPE on ACT_RU_ENTITYLINK(REF_SCOPE_ID_, REF_SCOPE_TYPE_, LINK_TYPE_);
create index ACT_IDX_ENT_LNK_ROOT_SCOPE on ACT_RU_ENTITYLINK(ROOT_SCOPE_ID_, ROOT_SCOPE_TYPE_, LINK_TYPE_);
create index ACT_IDX_ENT_LNK_SCOPE_DEF on ACT_RU_ENTITYLINK(SCOPE_DEFINITION_ID_, SCOPE_TYPE_, LINK_TYPE_);

create table ACT_HI_ENTITYLINK (
    ID_ varchar(64) COMMENT '主键 ID',
    LINK_TYPE_ varchar(255) COMMENT '关联类型',
    CREATE_TIME_ datetime(3) COMMENT '创建时间',
    SCOPE_ID_ varchar(255) COMMENT '作用域 ID',
    SUB_SCOPE_ID_ varchar(255) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    SCOPE_DEFINITION_ID_ varchar(255) COMMENT '作用域定义 ID',
    PARENT_ELEMENT_ID_ varchar(255) COMMENT '父流程元素 ID',
    REF_SCOPE_ID_ varchar(255) COMMENT '引用作用域 ID',
    REF_SCOPE_TYPE_ varchar(255) COMMENT '引用作用域类型',
    REF_SCOPE_DEFINITION_ID_ varchar(255) COMMENT '引用作用域定义 ID',
    ROOT_SCOPE_ID_ varchar(255) COMMENT '根作用域 ID',
    ROOT_SCOPE_TYPE_ varchar(255) COMMENT '根作用域类型',
    HIERARCHY_TYPE_ varchar(255) COMMENT '层级类型',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 历史实体关联表';

create index ACT_IDX_HI_ENT_LNK_SCOPE on ACT_HI_ENTITYLINK(SCOPE_ID_, SCOPE_TYPE_, LINK_TYPE_);
create index ACT_IDX_HI_ENT_LNK_REF_SCOPE on ACT_HI_ENTITYLINK(REF_SCOPE_ID_, REF_SCOPE_TYPE_, LINK_TYPE_);
create index ACT_IDX_HI_ENT_LNK_ROOT_SCOPE on ACT_HI_ENTITYLINK(ROOT_SCOPE_ID_, ROOT_SCOPE_TYPE_, LINK_TYPE_);
create index ACT_IDX_HI_ENT_LNK_SCOPE_DEF on ACT_HI_ENTITYLINK(SCOPE_DEFINITION_ID_, SCOPE_TYPE_, LINK_TYPE_);


create table ACT_RU_IDENTITYLINK (
    ID_ varchar(64) COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    GROUP_ID_ varchar(255) COMMENT '用户组 ID',
    TYPE_ varchar(255) COMMENT '类型',
    USER_ID_ varchar(255) COMMENT '用户 ID',
    TASK_ID_ varchar(64) COMMENT '任务 ID',
    PROC_INST_ID_ varchar(64) COMMENT '流程实例 ID',
    PROC_DEF_ID_ varchar(64) COMMENT '流程定义 ID',
    SCOPE_ID_ varchar(255) COMMENT '作用域 ID',
    SUB_SCOPE_ID_ varchar(255) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    SCOPE_DEFINITION_ID_ varchar(255) COMMENT '作用域定义 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 运行时身份关联表（候选办理人/组等）';

create index ACT_IDX_IDENT_LNK_USER on ACT_RU_IDENTITYLINK(USER_ID_);
create index ACT_IDX_IDENT_LNK_GROUP on ACT_RU_IDENTITYLINK(GROUP_ID_);
create index ACT_IDX_IDENT_LNK_SCOPE on ACT_RU_IDENTITYLINK(SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_IDENT_LNK_SUB_SCOPE on ACT_RU_IDENTITYLINK(SUB_SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_IDENT_LNK_SCOPE_DEF on ACT_RU_IDENTITYLINK(SCOPE_DEFINITION_ID_, SCOPE_TYPE_);

create table ACT_HI_IDENTITYLINK (
    ID_ varchar(64) COMMENT '主键 ID',
    GROUP_ID_ varchar(255) COMMENT '用户组 ID',
    TYPE_ varchar(255) COMMENT '类型',
    USER_ID_ varchar(255) COMMENT '用户 ID',
    TASK_ID_ varchar(64) COMMENT '任务 ID',
    CREATE_TIME_ datetime(3) COMMENT '创建时间',
    PROC_INST_ID_ varchar(64) COMMENT '流程实例 ID',
    SCOPE_ID_ varchar(255) COMMENT '作用域 ID',
    SUB_SCOPE_ID_ varchar(255) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    SCOPE_DEFINITION_ID_ varchar(255) COMMENT '作用域定义 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 历史身份关联表';

create index ACT_IDX_HI_IDENT_LNK_USER on ACT_HI_IDENTITYLINK(USER_ID_);
create index ACT_IDX_HI_IDENT_LNK_SCOPE on ACT_HI_IDENTITYLINK(SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_HI_IDENT_LNK_SUB_SCOPE on ACT_HI_IDENTITYLINK(SUB_SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_HI_IDENT_LNK_SCOPE_DEF on ACT_HI_IDENTITYLINK(SCOPE_DEFINITION_ID_, SCOPE_TYPE_);


create table ACT_RU_JOB (
    ID_ varchar(64) NOT NULL COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    CATEGORY_ varchar(255) COMMENT '分类',
    TYPE_ varchar(255) NOT NULL COMMENT '类型',
    LOCK_EXP_TIME_ timestamp(3) NULL COMMENT '锁过期时间',
    LOCK_OWNER_ varchar(255) COMMENT '锁持有者',
    EXCLUSIVE_ boolean COMMENT '是否排他',
    EXECUTION_ID_ varchar(64) COMMENT '执行实例 ID',
    PROCESS_INSTANCE_ID_ varchar(64) COMMENT '流程实例 ID',
    PROC_DEF_ID_ varchar(64) COMMENT '流程定义 ID',
    ELEMENT_ID_ varchar(255) COMMENT '流程元素 ID',
    ELEMENT_NAME_ varchar(255) COMMENT '流程元素名称',
    SCOPE_ID_ varchar(255) COMMENT '作用域 ID',
    SUB_SCOPE_ID_ varchar(255) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    SCOPE_DEFINITION_ID_ varchar(255) COMMENT '作用域定义 ID',
    CORRELATION_ID_ varchar(255) COMMENT '关联标识',
    RETRIES_ integer COMMENT '重试次数',
    EXCEPTION_STACK_ID_ varchar(64) COMMENT '异常堆栈资源 ID',
    EXCEPTION_MSG_ varchar(4000) COMMENT '异常消息',
    DUEDATE_ timestamp(3) NULL COMMENT '到期时间',
    REPEAT_ varchar(255) COMMENT '重复周期（定时表达式）',
    HANDLER_TYPE_ varchar(255) COMMENT '处理器类型',
    HANDLER_CFG_ varchar(4000) COMMENT '处理器配置',
    CUSTOM_VALUES_ID_ varchar(64) COMMENT '自定义值资源 ID',
    CREATE_TIME_ timestamp(3) NULL COMMENT '创建时间',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 运行时异步作业表';

create table ACT_RU_TIMER_JOB (
    ID_ varchar(64) NOT NULL COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    CATEGORY_ varchar(255) COMMENT '分类',
    TYPE_ varchar(255) NOT NULL COMMENT '类型',
    LOCK_EXP_TIME_ timestamp(3) NULL COMMENT '锁过期时间',
    LOCK_OWNER_ varchar(255) COMMENT '锁持有者',
    EXCLUSIVE_ boolean COMMENT '是否排他',
    EXECUTION_ID_ varchar(64) COMMENT '执行实例 ID',
    PROCESS_INSTANCE_ID_ varchar(64) COMMENT '流程实例 ID',
    PROC_DEF_ID_ varchar(64) COMMENT '流程定义 ID',
    ELEMENT_ID_ varchar(255) COMMENT '流程元素 ID',
    ELEMENT_NAME_ varchar(255) COMMENT '流程元素名称',
    SCOPE_ID_ varchar(255) COMMENT '作用域 ID',
    SUB_SCOPE_ID_ varchar(255) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    SCOPE_DEFINITION_ID_ varchar(255) COMMENT '作用域定义 ID',
    CORRELATION_ID_ varchar(255) COMMENT '关联标识',
    RETRIES_ integer COMMENT '重试次数',
    EXCEPTION_STACK_ID_ varchar(64) COMMENT '异常堆栈资源 ID',
    EXCEPTION_MSG_ varchar(4000) COMMENT '异常消息',
    DUEDATE_ timestamp(3) NULL COMMENT '到期时间',
    REPEAT_ varchar(255) COMMENT '重复周期（定时表达式）',
    HANDLER_TYPE_ varchar(255) COMMENT '处理器类型',
    HANDLER_CFG_ varchar(4000) COMMENT '处理器配置',
    CUSTOM_VALUES_ID_ varchar(64) COMMENT '自定义值资源 ID',
    CREATE_TIME_ timestamp(3) NULL COMMENT '创建时间',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 运行时定时作业表';

create table ACT_RU_SUSPENDED_JOB (
    ID_ varchar(64) NOT NULL COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    CATEGORY_ varchar(255) COMMENT '分类',
    TYPE_ varchar(255) NOT NULL COMMENT '类型',
    EXCLUSIVE_ boolean COMMENT '是否排他',
    EXECUTION_ID_ varchar(64) COMMENT '执行实例 ID',
    PROCESS_INSTANCE_ID_ varchar(64) COMMENT '流程实例 ID',
    PROC_DEF_ID_ varchar(64) COMMENT '流程定义 ID',
    ELEMENT_ID_ varchar(255) COMMENT '流程元素 ID',
    ELEMENT_NAME_ varchar(255) COMMENT '流程元素名称',
    SCOPE_ID_ varchar(255) COMMENT '作用域 ID',
    SUB_SCOPE_ID_ varchar(255) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    SCOPE_DEFINITION_ID_ varchar(255) COMMENT '作用域定义 ID',
    CORRELATION_ID_ varchar(255) COMMENT '关联标识',
    RETRIES_ integer COMMENT '重试次数',
    EXCEPTION_STACK_ID_ varchar(64) COMMENT '异常堆栈资源 ID',
    EXCEPTION_MSG_ varchar(4000) COMMENT '异常消息',
    DUEDATE_ timestamp(3) NULL COMMENT '到期时间',
    REPEAT_ varchar(255) COMMENT '重复周期（定时表达式）',
    HANDLER_TYPE_ varchar(255) COMMENT '处理器类型',
    HANDLER_CFG_ varchar(4000) COMMENT '处理器配置',
    CUSTOM_VALUES_ID_ varchar(64) COMMENT '自定义值资源 ID',
    CREATE_TIME_ timestamp(3) NULL COMMENT '创建时间',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 运行时挂起作业表';

create table ACT_RU_DEADLETTER_JOB (
    ID_ varchar(64) NOT NULL COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    CATEGORY_ varchar(255) COMMENT '分类',
    TYPE_ varchar(255) NOT NULL COMMENT '类型',
    EXCLUSIVE_ boolean COMMENT '是否排他',
    EXECUTION_ID_ varchar(64) COMMENT '执行实例 ID',
    PROCESS_INSTANCE_ID_ varchar(64) COMMENT '流程实例 ID',
    PROC_DEF_ID_ varchar(64) COMMENT '流程定义 ID',
    ELEMENT_ID_ varchar(255) COMMENT '流程元素 ID',
    ELEMENT_NAME_ varchar(255) COMMENT '流程元素名称',
    SCOPE_ID_ varchar(255) COMMENT '作用域 ID',
    SUB_SCOPE_ID_ varchar(255) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    SCOPE_DEFINITION_ID_ varchar(255) COMMENT '作用域定义 ID',
    CORRELATION_ID_ varchar(255) COMMENT '关联标识',
    EXCEPTION_STACK_ID_ varchar(64) COMMENT '异常堆栈资源 ID',
    EXCEPTION_MSG_ varchar(4000) COMMENT '异常消息',
    DUEDATE_ timestamp(3) NULL COMMENT '到期时间',
    REPEAT_ varchar(255) COMMENT '重复周期（定时表达式）',
    HANDLER_TYPE_ varchar(255) COMMENT '处理器类型',
    HANDLER_CFG_ varchar(4000) COMMENT '处理器配置',
    CUSTOM_VALUES_ID_ varchar(64) COMMENT '自定义值资源 ID',
    CREATE_TIME_ timestamp(3) NULL COMMENT '创建时间',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 运行时死信作业表';

create table ACT_RU_HISTORY_JOB (
    ID_ varchar(64) NOT NULL COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    LOCK_EXP_TIME_ timestamp(3) NULL COMMENT '锁过期时间',
    LOCK_OWNER_ varchar(255) COMMENT '锁持有者',
    RETRIES_ integer COMMENT '重试次数',
    EXCEPTION_STACK_ID_ varchar(64) COMMENT '异常堆栈资源 ID',
    EXCEPTION_MSG_ varchar(4000) COMMENT '异常消息',
    HANDLER_TYPE_ varchar(255) COMMENT '处理器类型',
    HANDLER_CFG_ varchar(4000) COMMENT '处理器配置',
    CUSTOM_VALUES_ID_ varchar(64) COMMENT '自定义值资源 ID',
    ADV_HANDLER_CFG_ID_ varchar(64) COMMENT '高级处理器配置 ID',
    CREATE_TIME_ timestamp(3) NULL COMMENT '创建时间',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 历史归档作业表';

create table ACT_RU_EXTERNAL_JOB (
    ID_ varchar(64) NOT NULL COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    CATEGORY_ varchar(255) COMMENT '分类',
    TYPE_ varchar(255) NOT NULL COMMENT '类型',
    LOCK_EXP_TIME_ timestamp(3) NULL COMMENT '锁过期时间',
    LOCK_OWNER_ varchar(255) COMMENT '锁持有者',
    EXCLUSIVE_ boolean COMMENT '是否排他',
    EXECUTION_ID_ varchar(64) COMMENT '执行实例 ID',
    PROCESS_INSTANCE_ID_ varchar(64) COMMENT '流程实例 ID',
    PROC_DEF_ID_ varchar(64) COMMENT '流程定义 ID',
    ELEMENT_ID_ varchar(255) COMMENT '流程元素 ID',
    ELEMENT_NAME_ varchar(255) COMMENT '流程元素名称',
    SCOPE_ID_ varchar(255) COMMENT '作用域 ID',
    SUB_SCOPE_ID_ varchar(255) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    SCOPE_DEFINITION_ID_ varchar(255) COMMENT '作用域定义 ID',
    CORRELATION_ID_ varchar(255) COMMENT '关联标识',
    RETRIES_ integer COMMENT '重试次数',
    EXCEPTION_STACK_ID_ varchar(64) COMMENT '异常堆栈资源 ID',
    EXCEPTION_MSG_ varchar(4000) COMMENT '异常消息',
    DUEDATE_ timestamp(3) NULL COMMENT '到期时间',
    REPEAT_ varchar(255) COMMENT '重复周期（定时表达式）',
    HANDLER_TYPE_ varchar(255) COMMENT '处理器类型',
    HANDLER_CFG_ varchar(4000) COMMENT '处理器配置',
    CUSTOM_VALUES_ID_ varchar(64) COMMENT '自定义值资源 ID',
    CREATE_TIME_ timestamp(3) NULL COMMENT '创建时间',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 运行时外部作业表';

create index ACT_IDX_JOB_EXCEPTION_STACK_ID on ACT_RU_JOB(EXCEPTION_STACK_ID_);
create index ACT_IDX_JOB_CUSTOM_VALUES_ID on ACT_RU_JOB(CUSTOM_VALUES_ID_);
create index ACT_IDX_JOB_CORRELATION_ID on ACT_RU_JOB(CORRELATION_ID_);

create index ACT_IDX_TIMER_JOB_EXCEPTION_STACK_ID on ACT_RU_TIMER_JOB(EXCEPTION_STACK_ID_);
create index ACT_IDX_TIMER_JOB_CUSTOM_VALUES_ID on ACT_RU_TIMER_JOB(CUSTOM_VALUES_ID_);
create index ACT_IDX_TIMER_JOB_CORRELATION_ID on ACT_RU_TIMER_JOB(CORRELATION_ID_);
create index ACT_IDX_TIMER_JOB_DUEDATE on ACT_RU_TIMER_JOB(DUEDATE_); 

create index ACT_IDX_SUSPENDED_JOB_EXCEPTION_STACK_ID on ACT_RU_SUSPENDED_JOB(EXCEPTION_STACK_ID_);
create index ACT_IDX_SUSPENDED_JOB_CUSTOM_VALUES_ID on ACT_RU_SUSPENDED_JOB(CUSTOM_VALUES_ID_);
create index ACT_IDX_SUSPENDED_JOB_CORRELATION_ID on ACT_RU_SUSPENDED_JOB(CORRELATION_ID_);

create index ACT_IDX_DEADLETTER_JOB_EXCEPTION_STACK_ID on ACT_RU_DEADLETTER_JOB(EXCEPTION_STACK_ID_);
create index ACT_IDX_DEADLETTER_JOB_CUSTOM_VALUES_ID on ACT_RU_DEADLETTER_JOB(CUSTOM_VALUES_ID_);
create index ACT_IDX_DEADLETTER_JOB_CORRELATION_ID on ACT_RU_DEADLETTER_JOB(CORRELATION_ID_);

create index ACT_IDX_EXTERNAL_JOB_EXCEPTION_STACK_ID on ACT_RU_EXTERNAL_JOB(EXCEPTION_STACK_ID_);
create index ACT_IDX_EXTERNAL_JOB_CUSTOM_VALUES_ID on ACT_RU_EXTERNAL_JOB(CUSTOM_VALUES_ID_);
create index ACT_IDX_EXTERNAL_JOB_CORRELATION_ID on ACT_RU_EXTERNAL_JOB(CORRELATION_ID_);

alter table ACT_RU_JOB
    add constraint ACT_FK_JOB_EXCEPTION
    foreign key (EXCEPTION_STACK_ID_)
    references ACT_GE_BYTEARRAY (ID_);

alter table ACT_RU_JOB
    add constraint ACT_FK_JOB_CUSTOM_VALUES
    foreign key (CUSTOM_VALUES_ID_)
    references ACT_GE_BYTEARRAY (ID_);

alter table ACT_RU_TIMER_JOB
    add constraint ACT_FK_TIMER_JOB_EXCEPTION
    foreign key (EXCEPTION_STACK_ID_)
    references ACT_GE_BYTEARRAY (ID_);

alter table ACT_RU_TIMER_JOB
    add constraint ACT_FK_TIMER_JOB_CUSTOM_VALUES
    foreign key (CUSTOM_VALUES_ID_)
    references ACT_GE_BYTEARRAY (ID_);

alter table ACT_RU_SUSPENDED_JOB
    add constraint ACT_FK_SUSPENDED_JOB_EXCEPTION
    foreign key (EXCEPTION_STACK_ID_)
    references ACT_GE_BYTEARRAY (ID_);

alter table ACT_RU_SUSPENDED_JOB
    add constraint ACT_FK_SUSPENDED_JOB_CUSTOM_VALUES
    foreign key (CUSTOM_VALUES_ID_)
    references ACT_GE_BYTEARRAY (ID_);

alter table ACT_RU_DEADLETTER_JOB
    add constraint ACT_FK_DEADLETTER_JOB_EXCEPTION
    foreign key (EXCEPTION_STACK_ID_)
    references ACT_GE_BYTEARRAY (ID_);

alter table ACT_RU_DEADLETTER_JOB
    add constraint ACT_FK_DEADLETTER_JOB_CUSTOM_VALUES
    foreign key (CUSTOM_VALUES_ID_)
    references ACT_GE_BYTEARRAY (ID_);

alter table ACT_RU_EXTERNAL_JOB
    add constraint ACT_FK_EXTERNAL_JOB_EXCEPTION
    foreign key (EXCEPTION_STACK_ID_)
    references ACT_GE_BYTEARRAY (ID_);

alter table ACT_RU_EXTERNAL_JOB
    add constraint ACT_FK_EXTERNAL_JOB_CUSTOM_VALUES
    foreign key (CUSTOM_VALUES_ID_)
    references ACT_GE_BYTEARRAY (ID_);

create index ACT_IDX_JOB_SCOPE on ACT_RU_JOB(SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_JOB_SUB_SCOPE on ACT_RU_JOB(SUB_SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_JOB_SCOPE_DEF on ACT_RU_JOB(SCOPE_DEFINITION_ID_, SCOPE_TYPE_);

create index ACT_IDX_TJOB_SCOPE on ACT_RU_TIMER_JOB(SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_TJOB_SUB_SCOPE on ACT_RU_TIMER_JOB(SUB_SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_TJOB_SCOPE_DEF on ACT_RU_TIMER_JOB(SCOPE_DEFINITION_ID_, SCOPE_TYPE_); 

create index ACT_IDX_SJOB_SCOPE on ACT_RU_SUSPENDED_JOB(SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_SJOB_SUB_SCOPE on ACT_RU_SUSPENDED_JOB(SUB_SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_SJOB_SCOPE_DEF on ACT_RU_SUSPENDED_JOB(SCOPE_DEFINITION_ID_, SCOPE_TYPE_);   

create index ACT_IDX_DJOB_SCOPE on ACT_RU_DEADLETTER_JOB(SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_DJOB_SUB_SCOPE on ACT_RU_DEADLETTER_JOB(SUB_SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_DJOB_SCOPE_DEF on ACT_RU_DEADLETTER_JOB(SCOPE_DEFINITION_ID_, SCOPE_TYPE_); 

create index ACT_IDX_EJOB_SCOPE on ACT_RU_EXTERNAL_JOB(SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_EJOB_SUB_SCOPE on ACT_RU_EXTERNAL_JOB(SUB_SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_EJOB_SCOPE_DEF on ACT_RU_EXTERNAL_JOB(SCOPE_DEFINITION_ID_, SCOPE_TYPE_);

create table FLW_RU_BATCH (
    ID_ varchar(64) not null COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    TYPE_ varchar(64) not null COMMENT '类型',
    SEARCH_KEY_ varchar(255) COMMENT '搜索键',
    SEARCH_KEY2_ varchar(255) COMMENT '备用搜索键',
    CREATE_TIME_ datetime(3) not null COMMENT '创建时间',
    COMPLETE_TIME_ datetime(3) COMMENT '完成时间',
    STATUS_ varchar(255) COMMENT '状态',
    BATCH_DOC_ID_ varchar(64) COMMENT '批处理结果文档 ID',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 批处理主表';

create table FLW_RU_BATCH_PART (
    ID_ varchar(64) not null COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    BATCH_ID_ varchar(64) COMMENT '批处理 ID',
    TYPE_ varchar(64) not null COMMENT '类型',
    SCOPE_ID_ varchar(64) COMMENT '作用域 ID',
    SUB_SCOPE_ID_ varchar(64) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(64) COMMENT '作用域类型',
    SEARCH_KEY_ varchar(255) COMMENT '搜索键',
    SEARCH_KEY2_ varchar(255) COMMENT '备用搜索键',
    CREATE_TIME_ datetime(3) not null COMMENT '创建时间',
    COMPLETE_TIME_ datetime(3) COMMENT '完成时间',
    STATUS_ varchar(255) COMMENT '状态',
    RESULT_DOC_ID_ varchar(64) COMMENT '批处理结果文档 ID',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 批处理分片表';

create index FLW_IDX_BATCH_PART on FLW_RU_BATCH_PART(BATCH_ID_);

alter table FLW_RU_BATCH_PART
    add constraint FLW_FK_BATCH_PART_PARENT
    foreign key (BATCH_ID_)
    references FLW_RU_BATCH (ID_);

create table ACT_RU_TASK (
    ID_ varchar(64) COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    EXECUTION_ID_ varchar(64) COMMENT '执行实例 ID',
    PROC_INST_ID_ varchar(64) COMMENT '流程实例 ID',
    PROC_DEF_ID_ varchar(64) COMMENT '流程定义 ID',
    TASK_DEF_ID_ varchar(64) COMMENT '任务定义 ID',
    SCOPE_ID_ varchar(255) COMMENT '作用域 ID',
    SUB_SCOPE_ID_ varchar(255) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    SCOPE_DEFINITION_ID_ varchar(255) COMMENT '作用域定义 ID',
    PROPAGATED_STAGE_INST_ID_ varchar(255) COMMENT '传播阶段实例 ID',
    STATE_ varchar(255) COMMENT '状态',
    NAME_ varchar(255) COMMENT '名称',
    PARENT_TASK_ID_ varchar(64) COMMENT '父任务 ID',
    DESCRIPTION_ varchar(4000) COMMENT '描述',
    TASK_DEF_KEY_ varchar(255) COMMENT '任务定义键',
    OWNER_ varchar(255) COMMENT '任务所有者 ID',
    ASSIGNEE_ varchar(255) COMMENT '任务办理人 ID',
    DELEGATION_ varchar(64) COMMENT '委托状态',
    PRIORITY_ integer COMMENT '优先级',
    CREATE_TIME_ timestamp(3) NULL COMMENT '创建时间',
    IN_PROGRESS_TIME_ datetime(3) COMMENT '开始处理时间',
    IN_PROGRESS_STARTED_BY_ varchar(255) COMMENT '进行中任务的启动人 ID',
    CLAIM_TIME_ datetime(3) COMMENT '任务签收时间',
    CLAIMED_BY_ varchar(255) COMMENT '签收人 ID',
    SUSPENDED_TIME_ datetime(3) COMMENT '挂起时间',
    SUSPENDED_BY_ varchar(255) COMMENT '挂起操作人 ID',
    IN_PROGRESS_DUE_DATE_ datetime(3) COMMENT '进行中任务的到期时间',
    DUE_DATE_ datetime(3) COMMENT '到期时间',
    CATEGORY_ varchar(255) COMMENT '分类',
    SUSPENSION_STATE_ integer COMMENT '挂起状态',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    FORM_KEY_ varchar(255) COMMENT '表单键',
    IS_COUNT_ENABLED_ TINYINT COMMENT '是否启用计数',
    VAR_COUNT_ integer COMMENT '变量数量',
    ID_LINK_COUNT_ integer COMMENT '身份关联数量',
    SUB_TASK_COUNT_ integer COMMENT '子任务数量',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 运行时任务表';

create index ACT_IDX_TASK_CREATE on ACT_RU_TASK(CREATE_TIME_);
create index ACT_IDX_TASK_SCOPE on ACT_RU_TASK(SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_TASK_SUB_SCOPE on ACT_RU_TASK(SUB_SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_TASK_SCOPE_DEF on ACT_RU_TASK(SCOPE_DEFINITION_ID_, SCOPE_TYPE_);

create table ACT_HI_TASKINST (
    ID_ varchar(64) not null COMMENT '主键 ID',
    REV_ integer default 1 COMMENT '乐观锁版本号',
    PROC_DEF_ID_ varchar(64) COMMENT '流程定义 ID',
    TASK_DEF_ID_ varchar(64) COMMENT '任务定义 ID',
    TASK_DEF_KEY_ varchar(255) COMMENT '任务定义键',
    PROC_INST_ID_ varchar(64) COMMENT '流程实例 ID',
    EXECUTION_ID_ varchar(64) COMMENT '执行实例 ID',
    SCOPE_ID_ varchar(255) COMMENT '作用域 ID',
    SUB_SCOPE_ID_ varchar(255) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    SCOPE_DEFINITION_ID_ varchar(255) COMMENT '作用域定义 ID',
    PROPAGATED_STAGE_INST_ID_ varchar(255) COMMENT '传播阶段实例 ID',
    STATE_ varchar(255) COMMENT '状态',
    NAME_ varchar(255) COMMENT '名称',
    PARENT_TASK_ID_ varchar(64) COMMENT '父任务 ID',
    DESCRIPTION_ varchar(4000) COMMENT '描述',
    OWNER_ varchar(255) COMMENT '任务所有者 ID',
    ASSIGNEE_ varchar(255) COMMENT '任务办理人 ID',
    START_TIME_ datetime(3) not null COMMENT '开始时间',
    IN_PROGRESS_TIME_ datetime(3) COMMENT '开始处理时间',
    IN_PROGRESS_STARTED_BY_ varchar(255) COMMENT '进行中任务的启动人 ID',
    CLAIM_TIME_ datetime(3) COMMENT '任务签收时间',
    CLAIMED_BY_ varchar(255) COMMENT '签收人 ID',
    SUSPENDED_TIME_ datetime(3) COMMENT '挂起时间',
    SUSPENDED_BY_ varchar(255) COMMENT '挂起操作人 ID',
    END_TIME_ datetime(3) COMMENT '结束时间',
    COMPLETED_BY_ varchar(255) COMMENT '完成人 ID',
    DURATION_ bigint COMMENT '耗时（毫秒）',
    DELETE_REASON_ varchar(4000) COMMENT '删除原因',
    PRIORITY_ integer COMMENT '优先级',
    IN_PROGRESS_DUE_DATE_ datetime(3) COMMENT '进行中任务的到期时间',
    DUE_DATE_ datetime(3) COMMENT '到期时间',
    FORM_KEY_ varchar(255) COMMENT '表单键',
    CATEGORY_ varchar(255) COMMENT '分类',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    LAST_UPDATED_TIME_ datetime(3) COMMENT '最后更新时间',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 历史任务实例表';

create table ACT_HI_TSK_LOG (
    ID_ bigint auto_increment COMMENT '主键 ID',
    TYPE_ varchar(64) COMMENT '类型',
    TASK_ID_ varchar(64) not null COMMENT '任务 ID',
    TIME_STAMP_ timestamp(3) not null COMMENT '时间戳',
    USER_ID_ varchar(255) COMMENT '用户 ID',
    DATA_ varchar(4000) COMMENT '数据内容',
    EXECUTION_ID_ varchar(64) COMMENT '执行实例 ID',
    PROC_INST_ID_ varchar(64) COMMENT '流程实例 ID',
    PROC_DEF_ID_ varchar(64) COMMENT '流程定义 ID',
    SCOPE_ID_ varchar(255) COMMENT '作用域 ID',
    SCOPE_DEFINITION_ID_ varchar(255) COMMENT '作用域定义 ID',
    SUB_SCOPE_ID_ varchar(255) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 任务办理历史日志表';

create index ACT_IDX_HI_TASK_SCOPE on ACT_HI_TASKINST(SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_HI_TASK_SUB_SCOPE on ACT_HI_TASKINST(SUB_SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_HI_TASK_SCOPE_DEF on ACT_HI_TASKINST(SCOPE_DEFINITION_ID_, SCOPE_TYPE_);
create index ACT_IDX_ACT_HI_TSK_LOG_TASK on ACT_HI_TSK_LOG(TASK_ID_);


create table ACT_RU_VARIABLE (
    ID_ varchar(64) not null COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    TYPE_ varchar(255) not null COMMENT '类型',
    NAME_ varchar(255) not null COMMENT '名称',
    EXECUTION_ID_ varchar(64) COMMENT '执行实例 ID',
    PROC_INST_ID_ varchar(64) COMMENT '流程实例 ID',
    TASK_ID_ varchar(64) COMMENT '任务 ID',
    SCOPE_ID_ varchar(255) COMMENT '作用域 ID',
    SUB_SCOPE_ID_ varchar(255) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    BYTEARRAY_ID_ varchar(64) COMMENT '字节数组资源 ID',
    DOUBLE_ double COMMENT '双精度数值',
    LONG_ bigint COMMENT '长整型数值',
    TEXT_ varchar(4000) COMMENT '文本内容',
    TEXT2_ varchar(4000) COMMENT '备用文本内容',
    META_INFO_ varchar(4000) COMMENT '元数据信息',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 运行时变量表';

create index ACT_IDX_RU_VAR_SCOPE_ID_TYPE on ACT_RU_VARIABLE(SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_RU_VAR_SUB_ID_TYPE on ACT_RU_VARIABLE(SUB_SCOPE_ID_, SCOPE_TYPE_);

alter table ACT_RU_VARIABLE 
    add constraint ACT_FK_VAR_BYTEARRAY 
    foreign key (BYTEARRAY_ID_) 
    references ACT_GE_BYTEARRAY (ID_);

create table ACT_HI_VARINST (
    ID_ varchar(64) not null COMMENT '主键 ID',
    REV_ integer default 1 COMMENT '乐观锁版本号',
    PROC_INST_ID_ varchar(64) COMMENT '流程实例 ID',
    EXECUTION_ID_ varchar(64) COMMENT '执行实例 ID',
    TASK_ID_ varchar(64) COMMENT '任务 ID',
    NAME_ varchar(255) not null COMMENT '名称',
    VAR_TYPE_ varchar(100) COMMENT '变量类型',
    SCOPE_ID_ varchar(255) COMMENT '作用域 ID',
    SUB_SCOPE_ID_ varchar(255) COMMENT '子作用域 ID',
    SCOPE_TYPE_ varchar(255) COMMENT '作用域类型',
    BYTEARRAY_ID_ varchar(64) COMMENT '字节数组资源 ID',
    DOUBLE_ double COMMENT '双精度数值',
    LONG_ bigint COMMENT '长整型数值',
    TEXT_ varchar(4000) COMMENT '文本内容',
    TEXT2_ varchar(4000) COMMENT '备用文本内容',
    META_INFO_ varchar(4000) COMMENT '元数据信息',
    CREATE_TIME_ datetime(3) COMMENT '创建时间',
    LAST_UPDATED_TIME_ datetime(3) COMMENT '最后更新时间',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 历史变量实例表';

create index ACT_IDX_HI_PROCVAR_NAME_TYPE on ACT_HI_VARINST(NAME_, VAR_TYPE_);
create index ACT_IDX_HI_VAR_SCOPE_ID_TYPE on ACT_HI_VARINST(SCOPE_ID_, SCOPE_TYPE_);
create index ACT_IDX_HI_VAR_SUB_ID_TYPE on ACT_HI_VARINST(SUB_SCOPE_ID_, SCOPE_TYPE_);


create table ACT_RU_EVENT_SUBSCR (
    ID_ varchar(64) not null COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    EVENT_TYPE_ varchar(255) not null COMMENT '事件类型',
    EVENT_NAME_ varchar(255) COMMENT '事件名称',
    EXECUTION_ID_ varchar(64) COMMENT '执行实例 ID',
    PROC_INST_ID_ varchar(64) COMMENT '流程实例 ID',
    ACTIVITY_ID_ varchar(64) COMMENT '活动节点 ID',
    CONFIGURATION_ varchar(255) COMMENT '配置信息',
    CREATED_ timestamp(3) not null DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    PROC_DEF_ID_ varchar(64) COMMENT '流程定义 ID',
    SUB_SCOPE_ID_ varchar(64) COMMENT '子作用域 ID',
    SCOPE_ID_ varchar(64) COMMENT '作用域 ID',
    SCOPE_DEFINITION_ID_ varchar(64) COMMENT '作用域定义 ID',
    SCOPE_DEFINITION_KEY_ varchar(255) COMMENT '作用域定义键',
    SCOPE_TYPE_ varchar(64) COMMENT '作用域类型',
    LOCK_TIME_ timestamp(3) NULL COMMENT '加锁时间',
    LOCK_OWNER_ varchar(255) COMMENT '锁持有者',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 运行时事件订阅表';

create index ACT_IDX_EVENT_SUBSCR_CONFIG_ on ACT_RU_EVENT_SUBSCR(CONFIGURATION_);
create index ACT_IDX_EVENT_SUBSCR_EXEC_ID on ACT_RU_EVENT_SUBSCR(EXECUTION_ID_);
create index ACT_IDX_EVENT_SUBSCR_PROC_ID on ACT_RU_EVENT_SUBSCR(PROC_INST_ID_);
create index ACT_IDX_EVENT_SUBSCR_SCOPEREF_ on ACT_RU_EVENT_SUBSCR(SCOPE_ID_, SCOPE_TYPE_);

create table ACT_RE_DEPLOYMENT (
    ID_ varchar(64) COMMENT '主键 ID',
    NAME_ varchar(255) COMMENT '名称',
    CATEGORY_ varchar(255) COMMENT '分类',
    KEY_ varchar(255) COMMENT '业务键（随所属表用途变化）',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    DEPLOY_TIME_ timestamp(3) NULL COMMENT '部署时间',
    DERIVED_FROM_ varchar(64) COMMENT '派生来源流程定义 ID',
    DERIVED_FROM_ROOT_ varchar(64) COMMENT '派生来源根流程定义 ID',
    PARENT_DEPLOYMENT_ID_ varchar(255) COMMENT '父部署 ID',
    ENGINE_VERSION_ varchar(255) COMMENT '引擎版本',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 部署记录表';

create table ACT_RE_MODEL (
    ID_ varchar(64) not null COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    NAME_ varchar(255) COMMENT '名称',
    KEY_ varchar(255) COMMENT '业务键（随所属表用途变化）',
    CATEGORY_ varchar(255) COMMENT '分类',
    CREATE_TIME_ timestamp(3) null COMMENT '创建时间',
    LAST_UPDATE_TIME_ timestamp(3) null COMMENT '最后更新时间',
    VERSION_ integer COMMENT '版本号',
    META_INFO_ varchar(4000) COMMENT '元数据信息',
    DEPLOYMENT_ID_ varchar(64) COMMENT '部署 ID',
    EDITOR_SOURCE_VALUE_ID_ varchar(64) COMMENT '编辑器源内容资源 ID',
    EDITOR_SOURCE_EXTRA_VALUE_ID_ varchar(64) COMMENT '编辑器扩展源内容资源 ID',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 流程模型表';

create table ACT_RU_EXECUTION (
    ID_ varchar(64) COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    PROC_INST_ID_ varchar(64) COMMENT '流程实例 ID',
    BUSINESS_KEY_ varchar(255) COMMENT '业务键',
    PARENT_ID_ varchar(64) COMMENT '父执行实例 ID',
    PROC_DEF_ID_ varchar(64) COMMENT '流程定义 ID',
    SUPER_EXEC_ varchar(64) COMMENT '父执行实例 ID',
    ROOT_PROC_INST_ID_ varchar(64) COMMENT '根流程实例 ID',
    ACT_ID_ varchar(255) COMMENT '活动节点 ID',
    IS_ACTIVE_ TINYINT COMMENT '是否激活',
    IS_CONCURRENT_ TINYINT COMMENT '是否并行',
    IS_SCOPE_ TINYINT COMMENT '是否为作用域',
    IS_EVENT_SCOPE_ TINYINT COMMENT '是否为事件作用域',
    IS_MI_ROOT_ TINYINT COMMENT '是否为多实例根节点',
    SUSPENSION_STATE_ integer COMMENT '挂起状态',
    CACHED_ENT_STATE_ integer COMMENT '缓存的执行状态',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    NAME_ varchar(255) COMMENT '名称',
    START_ACT_ID_ varchar(255) COMMENT '开始活动节点 ID',
    START_TIME_ datetime(3) COMMENT '开始时间',
    START_USER_ID_ varchar(255) COMMENT '发起人 ID',
    LOCK_TIME_ timestamp(3) NULL COMMENT '加锁时间',
    LOCK_OWNER_ varchar(255) COMMENT '锁持有者',
    IS_COUNT_ENABLED_ TINYINT COMMENT '是否启用计数',
    EVT_SUBSCR_COUNT_ integer,  COMMENT '事件订阅数量'
    TASK_COUNT_ integer,  COMMENT '任务数量'
    JOB_COUNT_ integer,  COMMENT '作业数量'
    TIMER_JOB_COUNT_ integer COMMENT '定时作业数量',
    SUSP_JOB_COUNT_ integer COMMENT '挂起作业数量',
    DEADLETTER_JOB_COUNT_ integer COMMENT '死信作业数量',
    EXTERNAL_WORKER_JOB_COUNT_ integer COMMENT '外部工作线程作业数量',
    VAR_COUNT_ integer,  COMMENT '变量数量'
    ID_LINK_COUNT_ integer COMMENT '身份关联数量',
    CALLBACK_ID_ varchar(255) COMMENT '回调标识',
    CALLBACK_TYPE_ varchar(255) COMMENT '回调类型',
    REFERENCE_ID_ varchar(255) COMMENT '引用 ID',
    REFERENCE_TYPE_ varchar(255) COMMENT '引用类型',
    PROPAGATED_STAGE_INST_ID_ varchar(255) COMMENT '传播阶段实例 ID',
    BUSINESS_STATUS_ varchar(255) COMMENT '业务状态',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 运行时执行实例表';

create table ACT_RE_PROCDEF (
    ID_ varchar(64) not null COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    CATEGORY_ varchar(255) COMMENT '分类',
    NAME_ varchar(255) COMMENT '名称',
    KEY_ varchar(255) not null COMMENT '业务键（随所属表用途变化）',
    VERSION_ integer not null COMMENT '版本号',
    DEPLOYMENT_ID_ varchar(64) COMMENT '部署 ID',
    RESOURCE_NAME_ varchar(4000) COMMENT '资源名称',
    DGRM_RESOURCE_NAME_ varchar(4000) COMMENT '流程图资源名称',
    DESCRIPTION_ varchar(4000) COMMENT '描述',
    HAS_START_FORM_KEY_ TINYINT COMMENT '是否包含启动表单键',
    HAS_GRAPHICAL_NOTATION_ TINYINT COMMENT '是否有图形标识',
    SUSPENSION_STATE_ integer COMMENT '挂起状态',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    ENGINE_VERSION_ varchar(255) COMMENT '引擎版本',
    DERIVED_FROM_ varchar(64) COMMENT '派生来源流程定义 ID',
    DERIVED_FROM_ROOT_ varchar(64) COMMENT '派生来源根流程定义 ID',
    DERIVED_VERSION_ integer not null default 0 COMMENT '派生版本号',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 流程定义表';

create table ACT_EVT_LOG (
    LOG_NR_ bigint auto_increment COMMENT '事件日志序号',
    TYPE_ varchar(64) COMMENT '类型',
    PROC_DEF_ID_ varchar(64) COMMENT '流程定义 ID',
    PROC_INST_ID_ varchar(64) COMMENT '流程实例 ID',
    EXECUTION_ID_ varchar(64) COMMENT '执行实例 ID',
    TASK_ID_ varchar(64) COMMENT '任务 ID',
    TIME_STAMP_ timestamp(3) not null DEFAULT CURRENT_TIMESTAMP(3) COMMENT '时间戳',
    USER_ID_ varchar(255) COMMENT '用户 ID',
    DATA_ LONGBLOB COMMENT '数据内容',
    LOCK_OWNER_ varchar(255) COMMENT '锁持有者',
    LOCK_TIME_ timestamp(3) null COMMENT '加锁时间',
    IS_PROCESSED_ tinyint default 0 COMMENT '是否已处理',
    primary key (LOG_NR_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 事件日志表';

create table ACT_PROCDEF_INFO (
	ID_ varchar(64) not null,
    PROC_DEF_ID_ varchar(64) not null COMMENT '流程定义 ID',
    REV_ integer COMMENT '乐观锁版本号',
    INFO_JSON_ID_ varchar(64) COMMENT '流程定义信息 JSON 资源 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 流程定义扩展信息表';

create table ACT_RU_ACTINST (
    ID_ varchar(64) not null COMMENT '主键 ID',
    REV_ integer default 1 COMMENT '乐观锁版本号',
    PROC_DEF_ID_ varchar(64) not null COMMENT '流程定义 ID',
    PROC_INST_ID_ varchar(64) not null COMMENT '流程实例 ID',
    EXECUTION_ID_ varchar(64) not null COMMENT '执行实例 ID',
    ACT_ID_ varchar(255) not null COMMENT '活动节点 ID',
    TASK_ID_ varchar(64) COMMENT '任务 ID',
    CALL_PROC_INST_ID_ varchar(64) COMMENT '被调用的流程实例 ID',
    ACT_NAME_ varchar(255) COMMENT '活动节点名称',
    ACT_TYPE_ varchar(255) not null COMMENT '活动节点类型',
    ASSIGNEE_ varchar(255) COMMENT '任务办理人 ID',
    COMPLETED_BY_ varchar(255) COMMENT '完成人 ID',
    START_TIME_ datetime(3) not null COMMENT '开始时间',
    END_TIME_ datetime(3) COMMENT '结束时间',
    DURATION_ bigint COMMENT '耗时（毫秒）',
    TRANSACTION_ORDER_ integer COMMENT '事务顺序号',
    DELETE_REASON_ varchar(4000) COMMENT '删除原因',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 运行时活动实例表';

create index ACT_IDX_EXEC_BUSKEY on ACT_RU_EXECUTION(BUSINESS_KEY_);
create index ACT_IDC_EXEC_ROOT on ACT_RU_EXECUTION(ROOT_PROC_INST_ID_);
create index ACT_IDX_EXEC_REF_ID_ on ACT_RU_EXECUTION(REFERENCE_ID_);
create index ACT_IDX_VARIABLE_TASK_ID on ACT_RU_VARIABLE(TASK_ID_);
create index ACT_IDX_ATHRZ_PROCEDEF on ACT_RU_IDENTITYLINK(PROC_DEF_ID_);
create index ACT_IDX_INFO_PROCDEF on ACT_PROCDEF_INFO(PROC_DEF_ID_);

create index ACT_IDX_BYTEAR_DEPL on ACT_GE_BYTEARRAY(DEPLOYMENT_ID_);

create index ACT_IDX_RU_ACTI_START on ACT_RU_ACTINST(START_TIME_);
create index ACT_IDX_RU_ACTI_END on ACT_RU_ACTINST(END_TIME_);
create index ACT_IDX_RU_ACTI_PROC on ACT_RU_ACTINST(PROC_INST_ID_);
create index ACT_IDX_RU_ACTI_PROC_ACT on ACT_RU_ACTINST(PROC_INST_ID_, ACT_ID_);
create index ACT_IDX_RU_ACTI_EXEC on ACT_RU_ACTINST(EXECUTION_ID_);
create index ACT_IDX_RU_ACTI_EXEC_ACT on ACT_RU_ACTINST(EXECUTION_ID_, ACT_ID_);
create index ACT_IDX_RU_ACTI_TASK on ACT_RU_ACTINST(TASK_ID_);

alter table ACT_GE_BYTEARRAY
    add constraint ACT_FK_BYTEARR_DEPL 
    foreign key (DEPLOYMENT_ID_) 
    references ACT_RE_DEPLOYMENT (ID_);

alter table ACT_RE_PROCDEF
    add constraint ACT_UNIQ_PROCDEF
    unique (KEY_,VERSION_, DERIVED_VERSION_, TENANT_ID_);
    
alter table ACT_RU_EXECUTION
    add constraint ACT_FK_EXE_PROCINST 
    foreign key (PROC_INST_ID_) 
    references ACT_RU_EXECUTION (ID_) on delete cascade on update cascade;

alter table ACT_RU_EXECUTION
    add constraint ACT_FK_EXE_PARENT 
    foreign key (PARENT_ID_) 
    references ACT_RU_EXECUTION (ID_) on delete cascade;
    
alter table ACT_RU_EXECUTION
    add constraint ACT_FK_EXE_SUPER 
    foreign key (SUPER_EXEC_) 
    references ACT_RU_EXECUTION (ID_) on delete cascade;
    
alter table ACT_RU_EXECUTION
    add constraint ACT_FK_EXE_PROCDEF 
    foreign key (PROC_DEF_ID_) 
    references ACT_RE_PROCDEF (ID_);
    
alter table ACT_RU_IDENTITYLINK
    add constraint ACT_FK_TSKASS_TASK 
    foreign key (TASK_ID_) 
    references ACT_RU_TASK (ID_);
    
alter table ACT_RU_IDENTITYLINK
    add constraint ACT_FK_ATHRZ_PROCEDEF 
    foreign key (PROC_DEF_ID_) 
    references ACT_RE_PROCDEF(ID_);
    
alter table ACT_RU_IDENTITYLINK
    add constraint ACT_FK_IDL_PROCINST
    foreign key (PROC_INST_ID_) 
    references ACT_RU_EXECUTION (ID_);       
    
alter table ACT_RU_TASK
    add constraint ACT_FK_TASK_EXE
    foreign key (EXECUTION_ID_)
    references ACT_RU_EXECUTION (ID_);
    
alter table ACT_RU_TASK
    add constraint ACT_FK_TASK_PROCINST
    foreign key (PROC_INST_ID_)
    references ACT_RU_EXECUTION (ID_);
    
alter table ACT_RU_TASK
  	add constraint ACT_FK_TASK_PROCDEF
  	foreign key (PROC_DEF_ID_)
  	references ACT_RE_PROCDEF (ID_);
  
alter table ACT_RU_VARIABLE 
    add constraint ACT_FK_VAR_EXE 
    foreign key (EXECUTION_ID_) 
    references ACT_RU_EXECUTION (ID_);

alter table ACT_RU_VARIABLE
    add constraint ACT_FK_VAR_PROCINST
    foreign key (PROC_INST_ID_)
    references ACT_RU_EXECUTION(ID_);

alter table ACT_RU_JOB 
    add constraint ACT_FK_JOB_EXECUTION 
    foreign key (EXECUTION_ID_) 
    references ACT_RU_EXECUTION (ID_);
    
alter table ACT_RU_JOB 
    add constraint ACT_FK_JOB_PROCESS_INSTANCE 
    foreign key (PROCESS_INSTANCE_ID_) 
    references ACT_RU_EXECUTION (ID_);
    
alter table ACT_RU_JOB 
    add constraint ACT_FK_JOB_PROC_DEF
    foreign key (PROC_DEF_ID_) 
    references ACT_RE_PROCDEF (ID_);

alter table ACT_RU_TIMER_JOB 
    add constraint ACT_FK_TIMER_JOB_EXECUTION 
    foreign key (EXECUTION_ID_) 
    references ACT_RU_EXECUTION (ID_);
    
alter table ACT_RU_TIMER_JOB 
    add constraint ACT_FK_TIMER_JOB_PROCESS_INSTANCE 
    foreign key (PROCESS_INSTANCE_ID_) 
    references ACT_RU_EXECUTION (ID_);
    
alter table ACT_RU_TIMER_JOB 
    add constraint ACT_FK_TIMER_JOB_PROC_DEF
    foreign key (PROC_DEF_ID_) 
    references ACT_RE_PROCDEF (ID_);
    
alter table ACT_RU_SUSPENDED_JOB 
    add constraint ACT_FK_SUSPENDED_JOB_EXECUTION 
    foreign key (EXECUTION_ID_) 
    references ACT_RU_EXECUTION (ID_);
    
alter table ACT_RU_SUSPENDED_JOB 
    add constraint ACT_FK_SUSPENDED_JOB_PROCESS_INSTANCE 
    foreign key (PROCESS_INSTANCE_ID_) 
    references ACT_RU_EXECUTION (ID_);
    
alter table ACT_RU_SUSPENDED_JOB 
    add constraint ACT_FK_SUSPENDED_JOB_PROC_DEF
    foreign key (PROC_DEF_ID_) 
    references ACT_RE_PROCDEF (ID_);
    
alter table ACT_RU_DEADLETTER_JOB 
    add constraint ACT_FK_DEADLETTER_JOB_EXECUTION 
    foreign key (EXECUTION_ID_) 
    references ACT_RU_EXECUTION (ID_);
    
alter table ACT_RU_DEADLETTER_JOB 
    add constraint ACT_FK_DEADLETTER_JOB_PROCESS_INSTANCE 
    foreign key (PROCESS_INSTANCE_ID_) 
    references ACT_RU_EXECUTION (ID_);
    
alter table ACT_RU_DEADLETTER_JOB 
    add constraint ACT_FK_DEADLETTER_JOB_PROC_DEF
    foreign key (PROC_DEF_ID_) 
    references ACT_RE_PROCDEF (ID_);
    
alter table ACT_RU_EVENT_SUBSCR
    add constraint ACT_FK_EVENT_EXEC
    foreign key (EXECUTION_ID_)
    references ACT_RU_EXECUTION(ID_);
    
alter table ACT_RE_MODEL 
    add constraint ACT_FK_MODEL_SOURCE 
    foreign key (EDITOR_SOURCE_VALUE_ID_) 
    references ACT_GE_BYTEARRAY (ID_);

alter table ACT_RE_MODEL 
    add constraint ACT_FK_MODEL_SOURCE_EXTRA 
    foreign key (EDITOR_SOURCE_EXTRA_VALUE_ID_) 
    references ACT_GE_BYTEARRAY (ID_);
    
alter table ACT_RE_MODEL 
    add constraint ACT_FK_MODEL_DEPLOYMENT 
    foreign key (DEPLOYMENT_ID_) 
    references ACT_RE_DEPLOYMENT (ID_);        

alter table ACT_PROCDEF_INFO 
    add constraint ACT_FK_INFO_JSON_BA 
    foreign key (INFO_JSON_ID_) 
    references ACT_GE_BYTEARRAY (ID_);

alter table ACT_PROCDEF_INFO 
    add constraint ACT_FK_INFO_PROCDEF 
    foreign key (PROC_DEF_ID_) 
    references ACT_RE_PROCDEF (ID_);
    
alter table ACT_PROCDEF_INFO
    add constraint ACT_UNIQ_INFO_PROCDEF
    unique (PROC_DEF_ID_);

insert into ACT_GE_PROPERTY
values ('schema.version', '8.0.0.0', 1);

insert into ACT_GE_PROPERTY
values ('schema.history', 'create(8.0.0.0)', 1);

create table ACT_HI_PROCINST (
    ID_ varchar(64) not null COMMENT '主键 ID',
    REV_ integer default 1 COMMENT '乐观锁版本号',
    PROC_INST_ID_ varchar(64) not null COMMENT '流程实例 ID',
    BUSINESS_KEY_ varchar(255) COMMENT '业务键',
    PROC_DEF_ID_ varchar(64) not null COMMENT '流程定义 ID',
    START_TIME_ datetime(3) not null COMMENT '开始时间',
    END_TIME_ datetime(3) COMMENT '结束时间',
    DURATION_ bigint COMMENT '耗时（毫秒）',
    START_USER_ID_ varchar(255) COMMENT '发起人 ID',
    START_ACT_ID_ varchar(255) COMMENT '开始活动节点 ID',
    END_ACT_ID_ varchar(255) COMMENT '结束活动节点 ID',
    SUPER_PROCESS_INSTANCE_ID_ varchar(64) COMMENT '父流程实例 ID',
    DELETE_REASON_ varchar(4000) COMMENT '删除原因',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    NAME_ varchar(255) COMMENT '名称',
    CALLBACK_ID_ varchar(255) COMMENT '回调标识',
    CALLBACK_TYPE_ varchar(255) COMMENT '回调类型',
    REFERENCE_ID_ varchar(255) COMMENT '引用 ID',
    REFERENCE_TYPE_ varchar(255) COMMENT '引用类型',
    PROPAGATED_STAGE_INST_ID_ varchar(255) COMMENT '传播阶段实例 ID',
    BUSINESS_STATUS_ varchar(255) COMMENT '业务状态',
    END_USER_ID_ varchar(255) COMMENT '结束用户 ID',
    STATE_ varchar(255) COMMENT '状态',
    primary key (ID_),
    unique (PROC_INST_ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 历史流程实例表';

create table ACT_HI_ACTINST (
    ID_ varchar(64) not null COMMENT '主键 ID',
    REV_ integer default 1 COMMENT '乐观锁版本号',
    PROC_DEF_ID_ varchar(64) not null COMMENT '流程定义 ID',
    PROC_INST_ID_ varchar(64) not null COMMENT '流程实例 ID',
    EXECUTION_ID_ varchar(64) not null COMMENT '执行实例 ID',
    ACT_ID_ varchar(255) not null COMMENT '活动节点 ID',
    TASK_ID_ varchar(64) COMMENT '任务 ID',
    CALL_PROC_INST_ID_ varchar(64) COMMENT '被调用的流程实例 ID',
    ACT_NAME_ varchar(255) COMMENT '活动节点名称',
    ACT_TYPE_ varchar(255) not null COMMENT '活动节点类型',
    ASSIGNEE_ varchar(255) COMMENT '任务办理人 ID',
    COMPLETED_BY_ varchar(255) COMMENT '完成人 ID',
    START_TIME_ datetime(3) not null COMMENT '开始时间',
    END_TIME_ datetime(3) COMMENT '结束时间',
    TRANSACTION_ORDER_ integer COMMENT '事务顺序号',
    DURATION_ bigint COMMENT '耗时（毫秒）',
    DELETE_REASON_ varchar(4000) COMMENT '删除原因',
    TENANT_ID_ varchar(255) default '' COMMENT '租户 ID',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 历史活动实例表';

create table ACT_HI_DETAIL (
    ID_ varchar(64) not null COMMENT '主键 ID',
    TYPE_ varchar(255) not null COMMENT '类型',
    PROC_INST_ID_ varchar(64) COMMENT '流程实例 ID',
    EXECUTION_ID_ varchar(64) COMMENT '执行实例 ID',
    TASK_ID_ varchar(64) COMMENT '任务 ID',
    ACT_INST_ID_ varchar(64) COMMENT '活动实例 ID',
    NAME_ varchar(255) not null COMMENT '名称',
    VAR_TYPE_ varchar(255) COMMENT '变量类型',
    REV_ integer COMMENT '乐观锁版本号',
    TIME_ datetime(3) not null COMMENT '时间',
    BYTEARRAY_ID_ varchar(64) COMMENT '字节数组资源 ID',
    DOUBLE_ double COMMENT '双精度数值',
    LONG_ bigint COMMENT '长整型数值',
    TEXT_ varchar(4000) COMMENT '文本内容',
    TEXT2_ varchar(4000) COMMENT '备用文本内容',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 历史明细表';

create table ACT_HI_COMMENT (
    ID_ varchar(64) not null COMMENT '主键 ID',
    TYPE_ varchar(255) COMMENT '类型',
    TIME_ datetime(3) not null COMMENT '时间',
    USER_ID_ varchar(255) COMMENT '用户 ID',
    TASK_ID_ varchar(64) COMMENT '任务 ID',
    PROC_INST_ID_ varchar(64) COMMENT '流程实例 ID',
    ACTION_ varchar(255) COMMENT '操作动作',
    MESSAGE_ varchar(4000) COMMENT '消息内容',
    FULL_MSG_ LONGBLOB COMMENT '完整消息内容',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 历史评论表';

create table ACT_HI_ATTACHMENT (
    ID_ varchar(64) not null COMMENT '主键 ID',
    REV_ integer COMMENT '乐观锁版本号',
    USER_ID_ varchar(255) COMMENT '用户 ID',
    NAME_ varchar(255) COMMENT '名称',
    DESCRIPTION_ varchar(4000) COMMENT '描述',
    TYPE_ varchar(255) COMMENT '类型',
    TASK_ID_ varchar(64) COMMENT '任务 ID',
    PROC_INST_ID_ varchar(64) COMMENT '流程实例 ID',
    URL_ varchar(4000) COMMENT '地址',
    CONTENT_ID_ varchar(64) COMMENT '内容资源 ID',
    TIME_ datetime(3) COMMENT '时间',
    primary key (ID_)
) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE utf8_bin COMMENT='Flowable 历史附件表';


create index ACT_IDX_HI_PRO_INST_END on ACT_HI_PROCINST(END_TIME_);
create index ACT_IDX_HI_PRO_I_BUSKEY on ACT_HI_PROCINST(BUSINESS_KEY_);
create index ACT_IDX_HI_PRO_SUPER_PROCINST on ACT_HI_PROCINST(SUPER_PROCESS_INSTANCE_ID_);
create index ACT_IDX_HI_ACT_INST_START on ACT_HI_ACTINST(START_TIME_);
create index ACT_IDX_HI_ACT_INST_END on ACT_HI_ACTINST(END_TIME_);
create index ACT_IDX_HI_DETAIL_PROC_INST on ACT_HI_DETAIL(PROC_INST_ID_);
create index ACT_IDX_HI_DETAIL_ACT_INST on ACT_HI_DETAIL(ACT_INST_ID_);
create index ACT_IDX_HI_DETAIL_TIME on ACT_HI_DETAIL(TIME_);
create index ACT_IDX_HI_DETAIL_NAME on ACT_HI_DETAIL(NAME_);
create index ACT_IDX_HI_DETAIL_TASK_ID on ACT_HI_DETAIL(TASK_ID_);
create index ACT_IDX_HI_PROCVAR_PROC_INST on ACT_HI_VARINST(PROC_INST_ID_);
create index ACT_IDX_HI_PROCVAR_TASK_ID on ACT_HI_VARINST(TASK_ID_);
create index ACT_IDX_HI_PROCVAR_EXE on ACT_HI_VARINST(EXECUTION_ID_);
create index ACT_IDX_HI_ACT_INST_PROCINST on ACT_HI_ACTINST(PROC_INST_ID_, ACT_ID_);
create index ACT_IDX_HI_ACT_INST_EXEC on ACT_HI_ACTINST(EXECUTION_ID_, ACT_ID_);
create index ACT_IDX_HI_IDENT_LNK_TASK on ACT_HI_IDENTITYLINK(TASK_ID_);
create index ACT_IDX_HI_IDENT_LNK_PROCINST on ACT_HI_IDENTITYLINK(PROC_INST_ID_);
create index ACT_IDX_HI_TASK_INST_PROCINST on ACT_HI_TASKINST(PROC_INST_ID_);


-- ---------- event registry (process starter 传递依赖，装配期做版本校验) ----------
CREATE TABLE FLW_EVENT_DEPLOYMENT (
    ID_ VARCHAR(255) NOT NULL COMMENT '主键 ID',
    NAME_ VARCHAR(255) NULL COMMENT '名称',
    CATEGORY_ VARCHAR(255) NULL COMMENT '分类',
    DEPLOY_TIME_ datetime(3) NULL COMMENT '部署时间',
    TENANT_ID_ VARCHAR(255) NULL COMMENT '租户 ID',
    PARENT_DEPLOYMENT_ID_ VARCHAR(255) NULL COMMENT '父部署 ID',
    CONSTRAINT PK_FLW_EVENT_DEPLOYMENT PRIMARY KEY (ID_)
) COMMENT='Flowable 事件部署表';

CREATE TABLE FLW_EVENT_RESOURCE (
    ID_ VARCHAR(255) NOT NULL COMMENT '主键 ID',
    NAME_ VARCHAR(255) NULL COMMENT '名称',
    DEPLOYMENT_ID_ VARCHAR(255) NULL COMMENT '部署 ID',
    RESOURCE_BYTES_ LONGBLOB NULL COMMENT '资源二进制内容',
    CONSTRAINT PK_FLW_EVENT_RESOURCE PRIMARY KEY (ID_)
) COMMENT='Flowable 事件资源表';

CREATE TABLE FLW_EVENT_DEFINITION (
    ID_ VARCHAR(255) NOT NULL COMMENT '主键 ID',
    NAME_ VARCHAR(255) NULL COMMENT '名称',
    VERSION_ INT NULL COMMENT '版本号',
    KEY_ VARCHAR(255) NULL COMMENT '业务键（随所属表用途变化）',
    CATEGORY_ VARCHAR(255) NULL COMMENT '分类',
    DEPLOYMENT_ID_ VARCHAR(255) NULL COMMENT '部署 ID',
    TENANT_ID_ VARCHAR(255) NULL COMMENT '租户 ID',
    RESOURCE_NAME_ VARCHAR(255) NULL COMMENT '资源名称',
    DESCRIPTION_ VARCHAR(255) NULL COMMENT '描述',
    CONSTRAINT PK_FLW_EVENT_DEFINITION PRIMARY KEY (ID_)
) COMMENT='Flowable 事件定义表';

ALTER TABLE FLW_EVENT_RESOURCE
    ADD CONSTRAINT FLW_FK_EVENT_RSRC_DPL FOREIGN KEY (DEPLOYMENT_ID_) REFERENCES FLW_EVENT_DEPLOYMENT (ID_);

CREATE INDEX FLW_IDX_EVENT_RSRC_DPL ON FLW_EVENT_RESOURCE (DEPLOYMENT_ID_);

CREATE UNIQUE INDEX ACT_IDX_EVENT_DEF_UNIQ ON FLW_EVENT_DEFINITION(KEY_, VERSION_, TENANT_ID_);

CREATE TABLE FLW_CHANNEL_DEFINITION (
    ID_ VARCHAR(255) NOT NULL COMMENT '主键 ID',
    NAME_ VARCHAR(255) NULL COMMENT '名称',
    VERSION_ INT NULL COMMENT '版本号',
    KEY_ VARCHAR(255) NULL COMMENT '业务键（随所属表用途变化）',
    CATEGORY_ VARCHAR(255) NULL COMMENT '分类',
    TYPE_ VARCHAR(255) NULL COMMENT '类型',
    IMPLEMENTATION_ VARCHAR(255) NULL COMMENT '实现类',
    DEPLOYMENT_ID_ VARCHAR(255) NULL COMMENT '部署 ID',
    CREATE_TIME_ datetime(3) NULL COMMENT '创建时间',
    TENANT_ID_ VARCHAR(255) NULL COMMENT '租户 ID',
    RESOURCE_NAME_ VARCHAR(255) NULL COMMENT '资源名称',
    DESCRIPTION_ VARCHAR(255) NULL COMMENT '描述',
    CONSTRAINT PK_FLW_CHANNEL_DEFINITION PRIMARY KEY (ID_)
) COMMENT='Flowable 通道定义表';

CREATE UNIQUE INDEX ACT_IDX_CHANNEL_DEF_UNIQ ON FLW_CHANNEL_DEFINITION(KEY_, VERSION_, TENANT_ID_);

insert into ACT_GE_PROPERTY
values ('eventregistry.schema.version', '8.0.0.0', 1);

-- ---------- 平台侧流程业务表:模板目录 / 租户模型 / 审批留痕 ----------

