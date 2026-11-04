-- 执行前备份并用 SHOW COLUMNS FROM order_item 核对字段是否已存在。
-- dev 的 Hibernate update 可能已经加列；不要重复执行。
-- 不回填历史分类：当前分类不一定等于下单时分类，页面会说明历史回退口径。
ALTER TABLE order_item
    ADD COLUMN category_id_snapshot BIGINT NULL,
    ADD COLUMN category_name_snapshot VARCHAR(255) NULL;

-- 大数据量部署前，核对 orders 已有索引与 EXPLAIN，再按现场情况建立
-- (create_time, status) 等适用索引。本脚本不自动改动既有索引。
