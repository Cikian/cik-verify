package cn.cikian.captcha.server.resource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.List;

/**
 * <p>
 * 验证码背景图资源 MySQL 仓储
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Repository
public class ResourceRepository {

    private static final RowMapper<ResourceRecord> MAPPER = (rs, rowNum) -> new ResourceRecord(
            rs.getLong("id"),
            rs.getString("captcha_type"),
            ResourceStorageType.valueOf(rs.getString("storage_type")),
            rs.getString("location"),
            rs.getString("public_url"),
            rs.getString("object_key"),
            rs.getString("original_name"),
            rs.getString("content_type"),
            rs.getObject("size_bytes") == null ? null : rs.getLong("size_bytes"),
            rs.getObject("width") == null ? null : rs.getInt("width"),
            rs.getObject("height") == null ? null : rs.getInt("height"),
            rs.getString("checksum"),
            rs.getString("tag"),
            rs.getBoolean("enabled"),
            rs.getInt("sort_order"),
            toInstant(rs.getTimestamp("created_at")),
            toInstant(rs.getTimestamp("updated_at")));

    private final JdbcTemplate jdbcTemplate;

    public ResourceRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<ResourceRecord> findAll(String captchaType) {
        if (captchaType == null || captchaType.isBlank()) {
            return jdbcTemplate.query("SELECT * FROM captcha_resource ORDER BY sort_order, id", MAPPER);
        }
        return jdbcTemplate.query("SELECT * FROM captcha_resource WHERE captcha_type = ? ORDER BY sort_order, id",
                MAPPER, captchaType);
    }

    public List<ResourceRecord> findEnabled() {
        return jdbcTemplate.query("SELECT * FROM captcha_resource WHERE enabled = 1 ORDER BY sort_order, id", MAPPER);
    }

    public ResourceRecord findById(long id) {
        List<ResourceRecord> list = jdbcTemplate.query("SELECT * FROM captcha_resource WHERE id = ?", MAPPER, id);
        return list.isEmpty() ? null : list.get(0);
    }

    public long insert(ResourceRecord record) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                            INSERT INTO captcha_resource
                                (captcha_type, storage_type, location, public_url, object_key, original_name,
                                 content_type, size_bytes, width, height, checksum, tag, enabled, sort_order)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, record.captchaType());
            ps.setString(2, record.storageType().name());
            ps.setString(3, record.location());
            ps.setString(4, record.publicUrl());
            ps.setString(5, record.objectKey());
            ps.setString(6, record.originalName());
            ps.setString(7, record.contentType());
            ps.setObject(8, record.sizeBytes());
            ps.setObject(9, record.width());
            ps.setObject(10, record.height());
            ps.setString(11, record.checksum());
            ps.setString(12, record.tag());
            ps.setBoolean(13, record.enabled());
            ps.setInt(14, record.sortOrder());
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("资源写入数据库失败：未返回主键");
        }
        return key.longValue();
    }

    public void updateEnabled(long id, boolean enabled) {
        jdbcTemplate.update("UPDATE captcha_resource SET enabled = ? WHERE id = ?", enabled ? 1 : 0, id);
    }

    public void delete(long id) {
        jdbcTemplate.update("DELETE FROM captcha_resource WHERE id = ?", id);
    }

    private static java.time.Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
