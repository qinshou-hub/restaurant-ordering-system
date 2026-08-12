-- 执行前需要人工检查当前表结构并备份数据库。
-- 本迁移仅为分类增加持久化展示顺序，不删除任何现有数据。

ALTER TABLE category
    ADD COLUMN sort_order INT NOT NULL DEFAULT 0 COMMENT '展示顺序，越小越靠前' AFTER status;

-- 按现有 ID 顺序初始化，保持迁移前后的菜单顺序一致。
SET @category_sort_order := -1;
UPDATE category
SET sort_order = (@category_sort_order := @category_sort_order + 1)
ORDER BY id ASC;

CREATE INDEX idx_category_sort_order_id
    ON category (sort_order, id);
