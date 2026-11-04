-- 正式环境先执行；仅新增布局存储，不改已有餐桌、二维码或账单。
CREATE TABLE IF NOT EXISTS dining_layout (
  restaurant_id BIGINT NOT NULL PRIMARY KEY,
  revision BIGINT NOT NULL DEFAULT 0,
  draft LONGTEXT NULL,
  published LONGTEXT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
