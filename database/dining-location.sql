-- 定位入桌增量迁移：先备份并核对字段，仅对尚未新增这些列的库执行一次。
-- 不猜测门店坐标；位置由管理员在“设置到店定位范围”中选择真实门店后保存。
ALTER TABLE restaurant ADD COLUMN latitude DOUBLE NULL,
  ADD COLUMN longitude DOUBLE NULL,
  ADD COLUMN location_radius INT NULL;
ALTER TABLE dining_member ADD COLUMN location_verified_until DATETIME(6) NULL;
-- 旧成员保留历史访问权，但未取得定位有效期前不能提交新菜品。历史订单不变。
