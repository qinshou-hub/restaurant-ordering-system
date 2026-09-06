-- 执行前需要人工检查当前表结构并备份数据库。
-- 本迁移只增加订单请求幂等字段和联合唯一约束，不修改历史订单业务数据。
-- 执行前请确认 orders.user_id 的现场类型为 BIGINT，且不存在同名字段或索引。

ALTER TABLE orders
    ADD COLUMN client_request_id VARCHAR(64) NULL
    COMMENT '客户端下单请求编号；历史订单允许为空';

ALTER TABLE orders
    ADD CONSTRAINT uk_orders_user_client_request
    UNIQUE (user_id, client_request_id);

-- 人工验证语句（默认不执行）：
-- SHOW COLUMNS FROM orders LIKE 'client_request_id';
-- SHOW INDEX FROM orders WHERE Key_name = 'uk_orders_user_client_request';
