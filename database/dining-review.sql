-- 已执行 dining-v2.sql 的现场：备份、停服，在副本演练后执行一次。
-- 不更改旧 MAKING/SERVED 状态，避免已经制作的菜品被重新审核。
ALTER TABLE dining_batch ADD COLUMN rejection_reason VARCHAR(200) NULL;
-- join_code 暂保留作为兼容列，不再返回或校验、不再用于顾客授权。
