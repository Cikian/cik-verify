-- 初始化示例应用、内置背景图资源与内置套餐
-- 生产环境请替换 demo-app 的 app_secret（至少 32 字符），或直接在管理端轮换

INSERT INTO captcha_app (app_id, app_name, enabled, default_type, ticket_ttl_seconds, app_secret,
  challenge_per_minute, verify_per_minute, challenge_per_day)
VALUES ('demo-app', '演示应用', 1, 'SLIDER', 120, 'dev-only-change-me-0123456789abcdef', 60, 120, 20000)
ON DUPLICATE KEY UPDATE updated_at = CURRENT_TIMESTAMP;

INSERT IGNORE INTO captcha_app_type (app_id, captcha_type) VALUES
  ('demo-app', 'SLIDER'), ('demo-app', 'ROTATE'), ('demo-app', 'CONCAT'),
  ('demo-app', 'WORD_IMAGE_CLICK'), ('demo-app', 'POW');

INSERT IGNORE INTO captcha_resource (captcha_type, storage_type, location, tag, enabled, sort_order, original_name, content_type)
VALUES
  ('SLIDER', 'CLASSPATH', 'META-INF/cut-image/resource/1.jpg', 'default', 1, 0, 'builtin-1.jpg', 'image/jpeg'),
  ('ROTATE', 'CLASSPATH', 'META-INF/cut-image/resource/1.jpg', 'default', 1, 0, 'builtin-1.jpg', 'image/jpeg'),
  ('CONCAT', 'CLASSPATH', 'META-INF/cut-image/resource/1.jpg', 'default', 1, 0, 'builtin-1.jpg', 'image/jpeg'),
  ('WORD_IMAGE_CLICK', 'CLASSPATH', 'META-INF/cut-image/resource/1.jpg', 'default', 1, 0, 'builtin-1.jpg', 'image/jpeg');

INSERT INTO captcha_setting (setting_key, setting_value)
VALUES ('resource.oss_thumbnail_suffix', '')
ON DUPLICATE KEY UPDATE setting_key = setting_key;

-- 内置套餐：已存在时保持管理端当前配置，不覆盖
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
