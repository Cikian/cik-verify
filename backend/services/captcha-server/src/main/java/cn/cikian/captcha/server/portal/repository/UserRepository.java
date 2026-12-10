package cn.cikian.captcha.server.portal.repository;

import cn.cikian.captcha.server.portal.domain.PortalUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * <p>
 * 门户客户账号持久化
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Repository
public class UserRepository {

    private static final RowMapper<PortalUser> MAPPER = UserRepository::mapUser;

    private final JdbcTemplate jdbcTemplate;

    public UserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<PortalUser> findByEmail(String email) {
        List<PortalUser> users = jdbcTemplate.query("""
                        SELECT id, email, password_hash, nickname, plan_code, status,
                               email_verified_at, last_login_at, last_login_ip,
                               failed_login_count, locked_until, created_at, updated_at
                        FROM captcha_user WHERE email = ?
                        """, MAPPER, normalizeEmail(email));
        return users.stream().findFirst();
    }

    public Optional<PortalUser> findById(long id) {
        List<PortalUser> users = jdbcTemplate.query("""
                        SELECT id, email, password_hash, nickname, plan_code, status,
                               email_verified_at, last_login_at, last_login_ip,
                               failed_login_count, locked_until, created_at, updated_at
                        FROM captcha_user WHERE id = ?
                        """, MAPPER, id);
        return users.stream().findFirst();
    }

    public long create(String email, String passwordHash, String nickname, String planCode,
                       Instant emailVerifiedAt) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO captcha_user
                        (email, password_hash, nickname, plan_code, status, email_verified_at)
                    VALUES (?, ?, ?, ?, 'ACTIVE', ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, normalizeEmail(email));
            statement.setString(2, passwordHash);
            statement.setString(3, nickname);
            statement.setString(4, planCode);
            statement.setTimestamp(5, emailVerifiedAt == null ? null : Timestamp.from(emailVerifiedAt));
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("创建用户失败");
        }
        return key.longValue();
    }

    public void updateLoginSuccess(long id, Instant at, String ip) {
        jdbcTemplate.update("""
                        UPDATE captcha_user
                        SET last_login_at = ?, last_login_ip = ?, failed_login_count = 0,
                            locked_until = NULL, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """, Timestamp.from(at), ip, id);
    }

    public void updateSecurity(long id, int failedLoginCount, Instant lockedUntil) {
        jdbcTemplate.update("""
                        UPDATE captcha_user
                        SET failed_login_count = ?, locked_until = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """, failedLoginCount,
                lockedUntil == null ? null : Timestamp.from(lockedUntil), id);
    }

    public void updatePassword(long id, String passwordHash) {
        jdbcTemplate.update("""
                        UPDATE captcha_user
                        SET password_hash = ?, failed_login_count = 0, locked_until = NULL,
                            updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """, passwordHash, id);
    }

    public void updatePlan(long id, String planCode) {
        jdbcTemplate.update("UPDATE captcha_user SET plan_code = ? WHERE id = ?", planCode, id);
    }

    public void updateStatus(long id, String status) {
        jdbcTemplate.update("UPDATE captcha_user SET status = ? WHERE id = ?", status, id);
    }

    public List<PortalUser> search(String keyword, String planCode, String status,
                                   int offset, int limit) {
        List<Object> args = new ArrayList<>();
        String where = buildWhere(keyword, planCode, status, args);
        args.add(limit);
        args.add(offset);
        return jdbcTemplate.query("""
                        SELECT id, email, password_hash, nickname, plan_code, status,
                               email_verified_at, last_login_at, last_login_ip,
                               failed_login_count, locked_until, created_at, updated_at
                        FROM captcha_user
                        """ + where + " ORDER BY id DESC LIMIT ? OFFSET ?", MAPPER, args.toArray());
    }

    public long count(String keyword, String planCode, String status) {
        List<Object> args = new ArrayList<>();
        String where = buildWhere(keyword, planCode, status, args);
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM captcha_user" + where,
                Long.class, args.toArray());
        return count == null ? 0 : count;
    }

    /**
     * 一次查出每个用户的自助应用数量（管理端列表用）
     */
    public Map<Long, Integer> countAppsByUser() {
        Map<Long, Integer> counts = new LinkedHashMap<>();
        jdbcTemplate.query("""
                        SELECT owner_user_id, COUNT(*) AS app_count
                        FROM captcha_app
                        WHERE owner_user_id IS NOT NULL
                        GROUP BY owner_user_id
                        """,
                rs -> {
                    counts.put(rs.getLong("owner_user_id"), rs.getInt("app_count"));
                });
        return counts;
    }

    private String buildWhere(String keyword, String planCode, String status, List<Object> args) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(email) LIKE ? OR LOWER(COALESCE(nickname, '')) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (planCode != null && !planCode.isBlank()) {
            where.append(" AND plan_code = ?");
            args.add(planCode.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        return where.toString();
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    private static PortalUser mapUser(ResultSet rs, int rowNum) throws SQLException {
        return new PortalUser(
                rs.getLong("id"),
                rs.getString("email"),
                rs.getString("password_hash"),
                rs.getString("nickname"),
                rs.getString("plan_code"),
                rs.getString("status"),
                instant(rs.getTimestamp("email_verified_at")),
                instant(rs.getTimestamp("last_login_at")),
                rs.getString("last_login_ip"),
                rs.getInt("failed_login_count"),
                instant(rs.getTimestamp("locked_until")),
                instant(rs.getTimestamp("created_at")),
                instant(rs.getTimestamp("updated_at")));
    }

    private static Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
