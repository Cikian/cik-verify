-- 已有 cik_captcha 库升级到“客户门户”版本（MySQL 5.7）
-- 用法：mysql -u cik_captcha -p cik_captcha < migration-portal.sql
-- 说明：
--   1) 本脚本只执行一次；重复执行 ALTER 会报列已存在，可忽略。
--   2) schema.sql 已包含同样结构，全新安装只需执行 schema.sql + data.sql。
--   3) 执行后建议在管理端检查套餐配置，并按需调整体验版配额。

ALTER TABLE captcha_app
  ADD COLUMN app_name VARCHAR(64) NULL AFTER app_id,
  ADD COLUMN owner_user_id BIGINT UNSIGNED NULL AFTER app_name,
  ADD COLUMN plan_code VARCHAR(32) NULL AFTER owner_user_id,
  ADD KEY idx_captcha_app_owner (owner_user_id),
  ADD KEY idx_captcha_app_plan (plan_code);

CREATE TABLE IF NOT EXISTS captcha_plan (
  plan_code VARCHAR(32) NOT NULL,
  plan_name VARCHAR(64) NOT NULL,
  description VARCHAR(255) NOT NULL DEFAULT '',
  max_apps INT NOT NULL DEFAULT 1,
  ticket_ttl_seconds INT NOT NULL DEFAULT 120,
  challenge_per_minute INT NOT NULL DEFAULT 30,
  verify_per_minute INT NOT NULL DEFAULT 60,
  challenge_per_day INT NOT NULL DEFAULT 5000,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  sort_order INT NOT NULL DEFAULT 0,
  builtin TINYINT(1) NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (plan_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS captcha_plan_type (
  plan_code VARCHAR(32) NOT NULL,
  captcha_type VARCHAR(32) NOT NULL,
  PRIMARY KEY (plan_code, captcha_type),
  CONSTRAINT fk_captcha_plan_type_plan FOREIGN KEY (plan_code) REFERENCES captcha_plan (plan_code) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS captcha_user (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  email VARCHAR(190) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  nickname VARCHAR(64) NULL,
  plan_code VARCHAR(32) NOT NULL DEFAULT 'TRIAL',
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  email_verified_at DATETIME NULL,
  last_login_at DATETIME NULL,
  last_login_ip VARCHAR(64) NULL,
  failed_login_count INT NOT NULL DEFAULT 0,
  locked_until DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_captcha_user_email (email),
  KEY idx_captcha_user_plan (plan_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS captcha_email_code (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  email VARCHAR(190) NOT NULL,
  purpose VARCHAR(32) NOT NULL,
  code_hash CHAR(64) NOT NULL,
  expires_at DATETIME NOT NULL,
  consumed_at DATETIME NULL,
  attempts INT NOT NULL DEFAULT 0,
  request_ip VARCHAR(64) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_captcha_email_code_lookup (email, purpose, created_at),
  KEY idx_captcha_email_code_expires (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS captcha_session (
  token_hash CHAR(64) NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  ip VARCHAR(64) NULL,
  user_agent VARCHAR(255) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_seen_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  expires_at DATETIME NOT NULL,
  PRIMARY KEY (token_hash),
  KEY idx_captcha_session_user (user_id),
  KEY idx_captcha_session_expires (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS captcha_audit_log (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NULL,
  email VARCHAR(190) NULL,
  actor VARCHAR(16) NOT NULL DEFAULT 'USER',
  action VARCHAR(64) NOT NULL,
  target VARCHAR(64) NULL,
  detail VARCHAR(255) NULL,
  ip VARCHAR(64) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_captcha_audit_user (user_id, created_at),
  KEY idx_captcha_audit_action (action, created_at),
  KEY idx_captcha_audit_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 内置套餐（已存在则保持管理端当前配置，不覆盖）
INSERT INTO captcha_plan (plan_code, plan_name, description, max_apps, ticket_ttl_seconds,
  challenge_per_minute, verify_per_minute, challenge_per_day, enabled, sort_order, builtin)
VALUES
  ('TRIAL', '体验版', '免费体验，适合个人项目验证', 1, 120, 30, 60, 5000, 1, 10, 1),
  ('PRO', '专业版', '适合中小型业务，开放全部验证码类型', 5, 120, 300, 600, 100000, 1, 20, 1),
  ('ENTERPRISE', '企业版', '高并发与专属支持', 50, 120, 3000, 6000, 1000000, 1, 30, 1)
ON DUPLICATE KEY UPDATE plan_code = plan_code;

INSERT IGNORE INTO captcha_plan_type (plan_code, captcha_type) VALUES
  ('TRIAL', 'SLIDER'), ('TRIAL', 'ROTATE'),
  ('PRO', 'SLIDER'), ('PRO', 'ROTATE'), ('PRO', 'CONCAT'), ('PRO', 'WORD_IMAGE_CLICK'), ('PRO', 'POW'),
  ('ENTERPRISE', 'SLIDER'), ('ENTERPRISE', 'ROTATE'), ('ENTERPRISE', 'CONCAT'),
  ('ENTERPRISE', 'WORD_IMAGE_CLICK'), ('ENTERPRISE', 'POW');
