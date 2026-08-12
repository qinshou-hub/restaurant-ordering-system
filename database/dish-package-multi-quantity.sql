-- 套餐分组多份选择增量迁移。
-- 执行前需要人工检查当前表结构并备份数据库。
-- 前提：dish_package_group 和 order_item_option 已由 dish-package.sql 创建。
-- 本文件只增加字段，不包含 DROP、DELETE 或数据批量改写。

-- 每个套餐分组要求选择的总份数。
-- 旧套餐默认保持 1，因此继续使用单选勾选模式。
ALTER TABLE dish_package_group
    ADD COLUMN required_quantity INT NOT NULL DEFAULT 1
        COMMENT '该分组必须选择的总份数，业务限制1至10'
        AFTER sort_order;

-- 下单时每个选项实际选择的份数快照。
-- 旧订单默认保持 1，历史展示行为不变。
ALTER TABLE order_item_option
    ADD COLUMN quantity INT NOT NULL DEFAULT 1
        COMMENT '该套餐选项的下单份数'
        AFTER additional_price;

-- 执行后人工验证建议：
-- SHOW COLUMNS FROM dish_package_group LIKE 'required_quantity';
-- SHOW COLUMNS FROM order_item_option LIKE 'quantity';
-- SELECT COUNT(*) FROM dish_package_group
-- WHERE required_quantity IS NULL OR required_quantity < 1 OR required_quantity > 10;
-- SELECT COUNT(*) FROM order_item_option
-- WHERE quantity IS NULL OR quantity < 1;
