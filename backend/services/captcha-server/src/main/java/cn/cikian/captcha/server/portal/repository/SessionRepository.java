package cn.cikian.captcha.server.portal.repository;

import cn.cikian.captcha.server.portal.domain.SessionRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * <p>
 * 门户会话持久化：token 只存 SHA-256 摘要
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Repository
public class SessionRepository {

    private final JdbcTemplate jdbcTemplate;

    public SessionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void create(String tokenHash, long userId, String ip, String userAgent,
                       Instant expiresAt) {
        jdbcTemplate.update("""
                        INSERT INTO captcha_session
                            (token_hash, user_id, ip, user_agent, expires_at, last_seen_at)
                        VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
                        """, tokenHash, userId, ip, truncate(userAgent, 255), Timestamp.from(expiresAt));
    }

    public Optional<SessionRecord> find(String tokenHash, Instant now) {
        List<SessionRecord> sessions = jdbcTemplate.query("""
                        SELECT token_hash, user_id, ip, user_agent, created_at, last_seen_at, expires_at
                        FROM captcha_session
                        WHERE token_hash = ? AND expires_at > ?
                        """,
                (rs, rowNum) -> new SessionRecord(
                        rs.getString("token_hash"), rs.getLong("user_id"), rs.getString("ip"),
                        rs.getString("user_agent"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("last_seen_at").toInstant(),
                        rs.getTimestamp("expires_at").toInstant()),
                tokenHash, Timestamp.from(now));
        return sessions.stream().findFirst();
    }

    public void delete(String tokenHash) {
        jdbcTemplate.update("DELETE FROM captcha_session WHERE token_hash = ?", tokenHash);
    }

    public void deleteByUser(long userId) {
        jdbcTemplate.update("DELETE FROM captcha_session WHERE user_id = ?", userId);
    }

    public void deleteByUserExcept(long userId, String keepTokenHash) {
        jdbcTemplate.update("DELETE FROM captcha_session WHERE user_id = ? AND token_hash <> ?",
                userId, keepTokenHash);
    }

    public void deleteExpired(Instant now) {
        jdbcTemplate.update("DELETE FROM captcha_session WHERE expires_at <= ?", Timestamp.from(now));
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
