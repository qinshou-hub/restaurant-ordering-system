-- 应用前备份；生产 ddl-auto=validate 时先迁移再发布。旧账号不自动升级。
ALTER TABLE users ADD COLUMN staff_role VARCHAR(20) NULL;
ALTER TABLE users ADD COLUMN staff_enabled BIT NULL;
ALTER TABLE users ADD COLUMN staff_manage_delegated BIT NULL;
UPDATE users SET staff_enabled=1,staff_manage_delegated=0;
ALTER TABLE dining_batch ADD COLUMN confirmed_at DATETIME(6) NULL;
ALTER TABLE dining_batch ADD COLUMN ready_at DATETIME(6) NULL;
ALTER TABLE dining_batch ADD COLUMN kitchen_acknowledged_returns INT NULL;
