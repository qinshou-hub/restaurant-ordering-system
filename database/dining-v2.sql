-- 新桌号点餐：先完成 multi-restaurant.sql，再备份、停服务、在副本演练本次迁移。
-- 一次性增量迁移；MySQL DDL 自动提交，失败必须检查并从备份恢复，不能直接重复执行。
-- 不迁移、不合并、不更改旧 orders/order_item 的状态与金额。
CREATE TABLE dining_bill (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  restaurant_id BIGINT NOT NULL,
  table_id BIGINT NOT NULL,
  table_code VARCHAR(30) NOT NULL,
  state VARCHAR(20) NOT NULL,
  join_code VARCHAR(16) NOT NULL,
  open_request_id VARCHAR(64) NOT NULL,
  opened_by BIGINT NOT NULL,
  opened_at DATETIME(6) NOT NULL,
  settled_at DATETIME(6) NULL,
  closed_at DATETIME(6) NULL,
  paid_amount DECIMAL(14,2) NOT NULL DEFAULT 0,
  payment_method VARCHAR(30) NULL,
  receipt_request_id VARCHAR(64) NULL,
  CONSTRAINT uk_dining_open_request UNIQUE(restaurant_id,opened_by,open_request_id),
  CONSTRAINT uk_dining_join_code UNIQUE(restaurant_id,table_id,join_code),
  CONSTRAINT fk_dining_restaurant FOREIGN KEY(restaurant_id) REFERENCES restaurant(id),
  CONSTRAINT fk_dining_table FOREIGN KEY(table_id) REFERENCES restaurant_table(id),
  INDEX idx_dining_active(restaurant_id,state,id),
  INDEX idx_dining_opened(restaurant_id,opened_at,id),
  INDEX idx_dining_settled(restaurant_id,settled_at,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE dining_member (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  bill_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  CONSTRAINT uk_dining_member UNIQUE(bill_id,user_id),
  CONSTRAINT fk_dining_member_bill FOREIGN KEY(bill_id) REFERENCES dining_bill(id),
  CONSTRAINT fk_dining_member_user FOREIGN KEY(user_id) REFERENCES users(id),
  INDEX idx_dining_member_user(user_id,bill_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE dining_batch (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  bill_id BIGINT NOT NULL,
  submitted_by BIGINT NOT NULL,
  batch_number INT NOT NULL,
  client_request_id VARCHAR(64) NOT NULL,
  request_hash VARCHAR(64) NOT NULL,
  state VARCHAR(20) NOT NULL,
  remark VARCHAR(200) NULL,
  rejection_reason VARCHAR(200) NULL,
  submitted_at DATETIME(6) NOT NULL,
  CONSTRAINT uk_dining_batch_request UNIQUE(bill_id,submitted_by,client_request_id),
  CONSTRAINT fk_dining_batch_bill FOREIGN KEY(bill_id) REFERENCES dining_bill(id),
  CONSTRAINT fk_dining_batch_user FOREIGN KEY(submitted_by) REFERENCES users(id),
  INDEX idx_dining_batch_bill(bill_id,batch_number,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE dining_line (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  batch_id BIGINT NOT NULL,
  dish_id BIGINT NOT NULL,
  dish_name VARCHAR(255) NOT NULL,
  category_id BIGINT NULL,
  category_name VARCHAR(255) NULL,
  unit_price DECIMAL(14,2) NOT NULL,
  quantity INT NOT NULL,
  returned_quantity INT NOT NULL DEFAULT 0,
  CONSTRAINT fk_dining_line_batch FOREIGN KEY(batch_id) REFERENCES dining_batch(id),
  CHECK(quantity>0 AND returned_quantity>=0 AND returned_quantity<=quantity),
  INDEX idx_dining_line_dish(dish_id,batch_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE dining_line_option (
  line_id BIGINT NOT NULL,
  option_position INT NOT NULL,
  group_id BIGINT NULL,
  dish_id BIGINT NULL,
  group_name VARCHAR(100) NULL,
  dish_name VARCHAR(255) NULL,
  additional_price DECIMAL(14,2) NULL,
  quantity INT NULL,
  PRIMARY KEY(line_id,option_position),
  CONSTRAINT fk_dining_option_line FOREIGN KEY(line_id) REFERENCES dining_line(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE dining_command (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  bill_id BIGINT NOT NULL,
  request_id VARCHAR(64) NOT NULL,
  payload_hash VARCHAR(64) NOT NULL,
  CONSTRAINT uk_dining_command UNIQUE(bill_id,request_id),
  CONSTRAINT fk_dining_command_bill FOREIGN KEY(bill_id) REFERENCES dining_bill(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
ALTER TABLE restaurant_table ADD COLUMN active_dining_bill_id BIGINT NULL,
  ADD CONSTRAINT fk_table_active_dining FOREIGN KEY(active_dining_bill_id) REFERENCES dining_bill(id),
  ADD CONSTRAINT uk_active_dining UNIQUE(active_dining_bill_id);

-- 升级后人工检查：原餐桌均应为空闲，旧订单保持原状，不自动进入后厨。
SELECT id,restaurant_id,table_code,active_dining_bill_id FROM restaurant_table;
SELECT restaurant_id,status,COUNT(*) FROM orders GROUP BY restaurant_id,status;
