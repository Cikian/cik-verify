-- v1.5.6 增量迁移：OSS 缩略图后缀配置
-- 已有库执行一次；全新库直接执行 schema.sql + data.sql 即可。
USE cik_captcha;

CREATE TABLE IF NOT EXISTS captcha_setting (
  setting_key VARCHAR(64) NOT NULL,
  setting_value VARCHAR(512) NOT NULL DEFAULT '',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (setting_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO captcha_setting (setting_key, setting_value)
VALUES ('resource.oss_thumbnail_suffix', '')
ON DUPLICATE KEY UPDATE setting_key = setting_key;
