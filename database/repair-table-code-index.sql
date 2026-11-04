-- 仅修复旧库餐桌编号全库唯一问题。先核对 SHOW CREATE TABLE restaurant_table。
-- 不更新、删除或搬迁任何餐桌数据；不需要重跑多餐厅迁移。
-- 适用前提：旧索引 uk_restaurant_table_code 只有 table_code 一列。
-- 执行前备份表结构并暂停餐桌写入；已是联合索引时不要执行。
SELECT INDEX_NAME,SEQ_IN_INDEX,COLUMN_NAME,NON_UNIQUE
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='restaurant_table'
ORDER BY INDEX_NAME,SEQ_IN_INDEX;

-- 应无结果：同店重复数据必须先人工核对，禁止自动删除。
SELECT restaurant_id,table_code,COUNT(*) FROM restaurant_table
GROUP BY restaurant_id,table_code HAVING COUNT(*)>1;

ALTER TABLE restaurant_table
  DROP INDEX uk_restaurant_table_code,
  ADD CONSTRAINT uk_restaurant_table_code UNIQUE(restaurant_id,table_code);

SHOW CREATE TABLE restaurant_table;
