-- 套餐功能数据库迁移草案（阶段一）
-- 重要：执行前需要人工检查当前表结构并备份数据库。
-- 本文件依据当前项目 Entity 和已知现场结构设计，当前阶段不得自动执行。
-- 请在执行前确认 MySQL 版本、dish 主键类型、存储引擎、字符集、排序规则和约束名称。
-- 本脚本不包含 DROP、DELETE、TRUNCATE，也不会迁移或修改现有业务数据。

-- 1. 菜品类型。旧菜品默认保持为普通菜品。
ALTER TABLE dish
    ADD COLUMN dish_type VARCHAR(20) NOT NULL DEFAULT 'NORMAL'
        COMMENT '菜品类型：NORMAL普通菜品，PACKAGE套餐';

-- 2. 套餐必选分组。第一版每个启用分组必须且只能选择一个选项。
CREATE TABLE dish_package_group (
    id BIGINT NOT NULL AUTO_INCREMENT,
    package_dish_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    status TINYINT NOT NULL DEFAULT 1,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_package_group_dish_status_sort
        (package_dish_id, status, sort_order),
    CONSTRAINT fk_package_group_dish
        FOREIGN KEY (package_dish_id)
        REFERENCES dish (id)
        ON DELETE RESTRICT
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;

-- 3. 套餐分组选项。additional_price 是相对套餐基础价格的加价。
CREATE TABLE dish_package_option (
    id BIGINT NOT NULL AUTO_INCREMENT,
    group_id BIGINT NOT NULL,
    option_dish_id BIGINT NOT NULL,
    additional_price DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    sort_order INT NOT NULL DEFAULT 0,
    status TINYINT NOT NULL DEFAULT 1,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_package_option_group_dish
        UNIQUE (group_id, option_dish_id),
    KEY idx_package_option_group_status_sort
        (group_id, status, sort_order),
    KEY idx_package_option_dish
        (option_dish_id),
    CONSTRAINT fk_package_option_group
        FOREIGN KEY (group_id)
        REFERENCES dish_package_group (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_package_option_dish
        FOREIGN KEY (option_dish_id)
        REFERENCES dish (id)
        ON DELETE RESTRICT
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;

-- 4. 订单套餐选择快照。
-- 本阶段只建立经人工审核后可迁移的表结构，不实现任何订单写入逻辑。
-- 配置 ID 不建立强外键，避免套餐配置调整影响历史订单；历史展示以快照字段为准。
CREATE TABLE order_item_option (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_item_id BIGINT NOT NULL,
    package_group_id BIGINT NULL,
    selected_dish_id BIGINT NULL,
    group_name VARCHAR(100) NOT NULL,
    selected_dish_name VARCHAR(255) NOT NULL,
    additional_price DECIMAL(10,2) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_order_item_option_item_sort
        (order_item_id, sort_order),
    CONSTRAINT fk_order_item_option_item
        FOREIGN KEY (order_item_id)
        REFERENCES order_item (id)
        ON DELETE CASCADE
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;


-- 业务层将在后续写入阶段强制校验：
-- 1. package_dish_id 必须对应 dish_type = 'PACKAGE'；
-- 2. option_dish_id 必须对应 dish_type = 'NORMAL'，且不能引用套餐自身；
-- 3. additional_price 不得小于 0；
-- 4. 每个启用分组至少存在一个启用且加价为 0.00 的选项；
-- 5. 第一版套餐最多 10 个分组，每个分组最多 30 个选项。
