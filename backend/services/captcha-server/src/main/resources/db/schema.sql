-- Cikian Captcha MySQL 5.7 schema（在目标库执行）
-- 用法：mysql -u root -p cik_captcha < schema.sql
-- 已有库升级请执行 migration-portal.sql（新增客户门户相关表与列）

CREATE TABLE IF NOT EXISTS captcha_app (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  app_id VARCHAR(32) NOT NULL,
  app_name VARCHAR(64) NULL,
  owner_user_id BIGINT UNSIGNED NULL,
  plan_code VARCHAR(32) NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  default_type VARCHAR(32) NOT NULL DEFAULT 'SLIDER',
  ticket_ttl_seconds INT NOT NULL DEFAULT 120,
  app_secret VARCHAR(128) NOT NULL,
  previous_secret VARCHAR(128) NULL,
  previous_secret_expires_at DATETIME NULL,
  challenge_per_minute INT NOT NULL DEFAULT 60,
  verify_per_minute INT NOT NULL DEFAULT 120,
  challenge_per_day INT NOT NULL DEFAULT 20000,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_captcha_app_app_id (app_id),
  KEY idx_captcha_app_owner (owner_user_id),
  KEY idx_captcha_app_plan (plan_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS captcha_app_type (
  app_id VARCHAR(32) NOT NULL,
  captcha_type VARCHAR(32) NOT NULL,
  PRIMARY KEY (app_id, captcha_type),
  CONSTRAINT fk_captcha_app_type_app FOREIGN KEY (app_id) REFERENCES captcha_app (app_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS captcha_app_ip (
  app_id VARCHAR(32) NOT NULL,
  cidr VARCHAR(64) NOT NULL,
  PRIMARY KEY (app_id, cidr),
  CONSTRAINT fk_captcha_app_ip_app FOREIGN KEY (app_id) REFERENCES captcha_app (app_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS captcha_resource (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  captcha_type VARCHAR(32) NOT NULL,
  storage_type VARCHAR(16) NOT NULL,
  location VARCHAR(1024) NOT NULL,
  public_url VARCHAR(1024) NULL,
  object_key VARCHAR(512) NULL,
  original_name VARCHAR(255) NULL,
  content_type VARCHAR(100) NULL,
  size_bytes BIGINT NULL,
  width INT NULL,
  height INT NULL,
  checksum CHAR(64) NULL,
  tag VARCHAR(64) NOT NULL DEFAULT 'default',
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_captcha_resource_type_enabled (captcha_type, enabled, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 管理端全局设置（如 OSS 缩略图后缀）；key/value 结构
CREATE TABLE IF NOT EXISTS captcha_setting (
  setting_key VARCHAR(64) NOT NULL,
  setting_value VARCHAR(512) NOT NULL DEFAULT '',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (setting_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------------
-- 客户门户
-- ---------------------------------------------------------------------------

-- 套餐：配额/可用类型/应用数量上限等均由管理端维护，代码只做策略校验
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

-- 门户客户账号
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

-- 邮箱验证码（只存 HMAC 摘要，不存明文）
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

-- 门户会话（只存 token 的 SHA-256 摘要）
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

-- 操作审计（门户用户与管理员动作）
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
