-- 多餐厅第一阶段：仅适用于尚未做多餐厅迁移的现有单店数据库。
-- 必须先停止旧后端并完整备份；先在备份副本演练，再人工执行本文件。
-- MySQL DDL 会自动提交，失败不能靠 ROLLBACK 撤销。不要反复执行，不要让 ddl-auto=update 代替迁移。
-- 执行账号需要 CREATE ROUTINE 权限。预检失败时不得跳过检查。
DELIMITER $$
CREATE PROCEDURE migrate_restaurants_v1()
BEGIN
  DECLARE old_index VARCHAR(128);
  DECLARE done INT DEFAULT 0;
  DECLARE code_indexes CURSOR FOR
    SELECT INDEX_NAME FROM information_schema.STATISTICS
      WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='restaurant_table'
        AND NON_UNIQUE=0 AND INDEX_NAME<>'PRIMARY'
      GROUP BY INDEX_NAME HAVING COUNT(*)=1 AND MAX(COLUMN_NAME)='table_code';
  DECLARE CONTINUE HANDLER FOR NOT FOUND SET done=1;
  IF EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='restaurant')
     OR EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='orders' AND COLUMN_NAME='restaurant_id')
  THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Already migrated or partially migrated: inspect schema and restore backup first'; END IF;
  IF (SELECT COUNT(*) FROM restaurant_config)<>1 OR NOT EXISTS (SELECT 1 FROM restaurant_config WHERE id=1 AND orderMode IN (0,1,2))
  THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Expected exactly one legacy config with id=1; inspect column naming and data'; END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='orders' AND INDEX_NAME='uk_orders_user_client_request')
  THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Apply/verify legacy order-idempotency migration first'; END IF;

  CREATE TABLE restaurant (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    status INT NOT NULL DEFAULT 1,
    create_time DATETIME(6) NOT NULL
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
  INSERT INTO restaurant(id,name,status,create_time) VALUES(1,'现有餐厅（请管理员修改名称）',1,NOW(6));

  ALTER TABLE category ADD COLUMN restaurant_id BIGINT NULL;
  ALTER TABLE dish ADD COLUMN restaurant_id BIGINT NULL;
  ALTER TABLE orders ADD COLUMN restaurant_id BIGINT NULL;
  ALTER TABLE restaurant_table ADD COLUMN restaurant_id BIGINT NULL;
  ALTER TABLE users ADD COLUMN restaurant_id BIGINT NULL;
  ALTER TABLE audit_log ADD COLUMN restaurant_id BIGINT NULL;
  UPDATE category SET restaurant_id=1 WHERE restaurant_id IS NULL;
  UPDATE dish SET restaurant_id=1 WHERE restaurant_id IS NULL;
  UPDATE orders SET restaurant_id=1 WHERE restaurant_id IS NULL;
  UPDATE restaurant_table SET restaurant_id=1 WHERE restaurant_id IS NULL;
  -- 旧审计记录不猜测归属，保留 NULL。旧商家也不自动授权，管理员核实后逐个分配。
  ALTER TABLE category MODIFY restaurant_id BIGINT NOT NULL, ADD CONSTRAINT fk_category_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurant(id);
  ALTER TABLE dish MODIFY restaurant_id BIGINT NOT NULL, ADD CONSTRAINT fk_dish_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurant(id);
  ALTER TABLE orders MODIFY restaurant_id BIGINT NOT NULL, ADD CONSTRAINT fk_orders_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurant(id);
  ALTER TABLE restaurant_table MODIFY restaurant_id BIGINT NOT NULL, ADD CONSTRAINT fk_table_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurant(id);
  ALTER TABLE users ADD CONSTRAINT fk_users_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurant(id);
  -- 配置与餐厅共用主键；配置表不能再独立生成 ID。
  ALTER TABLE restaurant_config MODIFY id BIGINT NOT NULL,
    ADD CONSTRAINT fk_config_restaurant FOREIGN KEY(id) REFERENCES restaurant(id);

  -- 旧幂等索引可能同时支撑user_id外键；先建立替代索引，避免MySQL拒绝DROP。
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='orders' AND COLUMN_NAME='user_id' AND SEQ_IN_INDEX=1
      AND INDEX_NAME<>'uk_orders_user_client_request') THEN
    CREATE INDEX idx_orders_user_fk ON orders(user_id);
  END IF;
  ALTER TABLE orders DROP INDEX uk_orders_user_client_request,
    ADD CONSTRAINT uk_orders_user_client_request UNIQUE(restaurant_id,user_id,client_request_id);
  -- 删除所有“桌号全库唯一”的旧约束，改为店内唯一；不假定现场自动生成的索引名。
  OPEN code_indexes;
  index_loop: LOOP
    FETCH code_indexes INTO old_index;
    IF done=1 THEN LEAVE index_loop; END IF;
    SET @restaurant_ddl=CONCAT('ALTER TABLE restaurant_table DROP INDEX `',REPLACE(old_index,'`','``'),'`');
    PREPARE restaurant_stmt FROM @restaurant_ddl;
    EXECUTE restaurant_stmt;
    DEALLOCATE PREPARE restaurant_stmt;
  END LOOP;
  CLOSE code_indexes;
  ALTER TABLE restaurant_table ADD CONSTRAINT uk_restaurant_table_code UNIQUE(restaurant_id,table_code);
  CREATE INDEX idx_category_restaurant_sort ON category(restaurant_id,sort_order,id);
  CREATE INDEX idx_dish_restaurant_status ON dish(restaurant_id,status,id);
  CREATE INDEX idx_orders_restaurant_status ON orders(restaurant_id,status,id);
  CREATE INDEX idx_orders_restaurant_user ON orders(restaurant_id,user_id,id);
  CREATE INDEX idx_audit_restaurant_time ON audit_log(restaurant_id,occurred_at,id);
END$$
DELIMITER ;
CALL migrate_restaurants_v1();
DROP PROCEDURE migrate_restaurants_v1;

-- 人工验收：旧数据均应仍在餐厅 1；旧商家保持未分配，由管理员界面逐个确认。
SELECT id,name,status FROM restaurant;
SELECT restaurant_id,COUNT(*) FROM orders GROUP BY restaurant_id;
SELECT id,nickname,role,restaurant_id FROM users WHERE role=1;
