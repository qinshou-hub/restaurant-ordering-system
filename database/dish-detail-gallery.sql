-- 菜品详情与多图片：阶段1、阶段2数据库结构草案
--
-- 重要：执行前需要人工检查当前表结构并备份数据库。
-- 本文件根据当前JPA Entity和业务代码设计，未连接现场数据库，
-- 不代表现场表结构、字符集、存储引擎或约束名称已经得到确认。
-- 请确认当前MySQL版本、dish主键类型和已有列定义后再执行。
-- 本文件不会由应用自动执行。

-- 1. 菜品长描述：纯文本，允许NULL并保留换行。
ALTER TABLE dish
    ADD COLUMN detail_description TEXT NULL COMMENT '菜品详情页纯文本长描述';

-- 2. 使现有列长度与当前业务层校验保持一致。
-- 执行前请先用 SHOW CREATE TABLE dish 人工确认现有列类型。
ALTER TABLE dish
    MODIFY COLUMN description VARCHAR(500) NULL,
    MODIFY COLUMN image_url VARCHAR(1000) NULL;

-- 3. 菜品图片表。
-- sort_order从0开始；同一菜品内不可重复。
-- 最多6张图片属于阶段2业务规则，不由本阶段DDL强制表达。
CREATE TABLE dish_image (
    id BIGINT NOT NULL AUTO_INCREMENT,
    dish_id BIGINT NOT NULL,
    image_url VARCHAR(1000) NOT NULL,
    storage_key VARCHAR(255) NOT NULL,
    content_type VARCHAR(50) NOT NULL,
    file_size BIGINT NOT NULL,
    content_hash CHAR(64) NOT NULL,
    sort_order INT NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_dish_image_dish_sort
        UNIQUE (dish_id, sort_order),
    CONSTRAINT uk_dish_image_storage_key
        UNIQUE (storage_key),
    CONSTRAINT uk_dish_image_dish_hash
        UNIQUE (dish_id, content_hash),
    CONSTRAINT fk_dish_image_dish
        FOREIGN KEY (dish_id)
        REFERENCES dish (id)
        ON DELETE CASCADE
);

-- uk_dish_image_dish_sort同时可支持按dish_id、sort_order的有序查询，
-- 因此不再额外创建完全重复的普通联合索引。

-- 未来人工回填示例（默认不执行）：
-- 请先解决URL重复、顺序和目标表已有数据，再根据现场数据编写正式脚本。
-- 阶段2加入storage_key、文件类型、大小和哈希后，旧URL不能直接回填为
-- 可删除的本地文件记录。若未来需要回填，应先确定文件实际存储来源，
-- 再为每条记录生成真实storage_key和内容元数据，不能用占位值冒充。
-- INSERT INTO dish_image (...)
-- SELECT ...
-- FROM dish
-- WHERE image_url IS NOT NULL
--   AND TRIM(image_url) <> '';
