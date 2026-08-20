-- 清理已下线的工作流模块遗留表
DROP TABLE IF EXISTS workflow_task_log;
DROP TABLE IF EXISTS workflow_task;
DROP TABLE IF EXISTS workflow_execution;
DROP TABLE IF EXISTS workflow_connection;
DROP TABLE IF EXISTS workflow_node;
DROP TABLE IF EXISTS workflow;
DROP TABLE IF EXISTS workflow_config;
