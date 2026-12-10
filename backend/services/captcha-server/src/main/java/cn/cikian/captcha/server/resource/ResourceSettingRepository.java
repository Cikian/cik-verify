package cn.cikian.captcha.server.resource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * <p>
 * 资源管理全局设置（MySQL key/value）：当前用于 OSS 缩略图后缀
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Repository
public class ResourceSettingRepository {

    private static final Logger log = LoggerFactory.getLogger(ResourceSettingRepository.class);

    /** OSS publicUrl 追加的缩略图后缀，如 !default */
    public static final String KEY_OSS_THUMBNAIL_SUFFIX = "resource.oss_thumbnail_suffix";

    private final JdbcTemplate jdbcTemplate;

    public ResourceSettingRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public String findOssThumbnailSuffix() {
        try {
            List<String> values = jdbcTemplate.queryForList(
                    "SELECT setting_value FROM captcha_setting WHERE setting_key = ?",
                    String.class, KEY_OSS_THUMBNAIL_SUFFIX);
            return values.isEmpty() || values.get(0) == null ? "" : values.get(0);
        } catch (DataAccessException e) {
            // 老库未执行迁移时不让整个验证码服务启动失败；配置功能需执行 migration-resource-settings.sql
            log.warn("读取 captcha_setting 失败，OSS 缩略图后缀暂不可用；请执行 db/migration-resource-settings.sql");
            return "";
        }
    }

    public void saveOssThumbnailSuffix(String suffix) {
        jdbcTemplate.update("""
                        INSERT INTO captcha_setting (setting_key, setting_value)
                        VALUES (?, ?)
                        ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value)
                        """,
                KEY_OSS_THUMBNAIL_SUFFIX, suffix);
    }
}
