package cn.cikian.captcha.server.portal.repository;

import cn.cikian.captcha.server.portal.domain.AuditEntry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * <p>
 * 操作审计持久化：门户用户动作与管理员动作
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Repository
public class AuditRepository {

    private static final RowMapper<AuditEntry> MAPPER = (rs, rowNum) -> new AuditEntry(
            rs.getLong("id"),
            rs.getObject("user_id") == null ? null : rs.getLong("user_id"),
            rs.getString("email"),
            rs.getString("actor"),
            rs.getString("action"),
            rs.getString("target"),
            rs.getString("detail"),
            rs.getString("ip"),
            rs.getTimestamp("created_at").toInstant());

    private final JdbcTemplate jdbcTemplate;

    public AuditRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void insert(Long userId, String email, String actor, String action,
                       String target, String detail, String ip) {
        jdbcTemplate.update("""
                        INSERT INTO captcha_audit_log
                            (user_id, email, actor, action, target, detail, ip)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """, userId, email, actor, action, target, truncate(detail, 255), ip);
    }

    public List<AuditEntry> findByUser(long userId, int limit) {
        return jdbcTemplate.query("""
                        SELECT id, user_id, email, actor, action, target, detail, ip, created_at
                        FROM captcha_audit_log WHERE user_id = ?
                        ORDER BY id DESC LIMIT ?
                        """, MAPPER, userId, limit);
    }

    public List<AuditEntry> search(String action, String keyword, Instant from, Instant to,
                                   int offset, int limit) {
        List<Object> args = new ArrayList<>();
        String where = buildWhere(action, keyword, from, to, args);
        args.add(limit);
        args.add(offset);
        return jdbcTemplate.query("""
                        SELECT id, user_id, email, actor, action, target, detail, ip, created_at
                        FROM captcha_audit_log
                        """ + where + " ORDER BY id DESC LIMIT ? OFFSET ?", MAPPER, args.toArray());
    }

    public long countSearch(String action, String keyword, Instant from, Instant to) {
        List<Object> args = new ArrayList<>();
        String where = buildWhere(action, keyword, from, to, args);
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM captcha_audit_log" + where,
                Long.class, args.toArray());
        return count == null ? 0 : count;
    }

    public void deleteOlderThan(Instant cutoff) {
        jdbcTemplate.update("DELETE FROM captcha_audit_log WHERE created_at < ?",
                Timestamp.from(cutoff));
    }

    private String buildWhere(String action, String keyword, Instant from, Instant to,
                              List<Object> args) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        if (action != null && !action.isBlank()) {
            where.append(" AND action = ?");
            args.add(action.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(COALESCE(email, '')) LIKE ? OR LOWER(COALESCE(target, '')) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (from != null) {
            where.append(" AND created_at >= ?");
            args.add(Timestamp.from(from));
        }
        if (to != null) {
            where.append(" AND created_at < ?");
            args.add(Timestamp.from(to));
        }
        return where.toString();
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
