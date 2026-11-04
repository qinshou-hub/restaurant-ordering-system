-- 生产环境（ddl-auto=validate）部署前由数据库管理员手工执行。
-- 开发环境 ddl-auto=update 会自动建表。不修改任何历史业务数据。
CREATE TABLE IF NOT EXISTS audit_log (
  id BIGINT NOT NULL AUTO_INCREMENT,
  actor_id BIGINT NOT NULL,
  actor_name VARCHAR(100) NOT NULL,
  actor_role INT NOT NULL,
  action VARCHAR(60) NOT NULL,
  object_type VARCHAR(30) NOT NULL,
  object_id BIGINT NULL,
  object_name VARCHAR(200) NOT NULL,
  summary TEXT NOT NULL,
  occurred_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_audit_time (occurred_at, id),
  KEY idx_audit_actor_time (actor_id, occurred_at),
  KEY idx_audit_action_time (action, occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
