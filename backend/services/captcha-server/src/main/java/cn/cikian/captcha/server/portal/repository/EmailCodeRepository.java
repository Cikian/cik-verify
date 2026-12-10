package cn.cikian.captcha.server.portal.repository;

import cn.cikian.captcha.server.portal.domain.EmailCode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * <p>
 * 邮箱验证码持久化：只保存 HMAC 摘要，不保存明文
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Repository
public class EmailCodeRepository {

    private final JdbcTemplate jdbcTemplate;

    public EmailCodeRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long insert(String email, String purpose, String codeHash, Instant expiresAt,
                       String requestIp) {
        org.springframework.jdbc.support.KeyHolder keyHolder =
                new org.springframework.jdbc.support.GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            java.sql.PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO captcha_email_code
                        (email, purpose, code_hash, expires_at, request_ip)
                    VALUES (?, ?, ?, ?, ?)
                    """, java.sql.Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, email);
            statement.setString(2, purpose);
            statement.setString(3, codeHash);
            statement.setTimestamp(4, Timestamp.from(expiresAt));
            statement.setString(5, requestIp);
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("创建邮箱验证码失败");
        }
        return key.longValue();
    }

    /**
     * 邮件发送失败时回滚已落库的验证码，避免用户收到不可用验证码 / 占用重发间隔
     */
    public void deleteById(long id) {
        jdbcTemplate.update("DELETE FROM captcha_email_code WHERE id = ?", id);
    }

    public Optional<EmailCode> findActive(String email, String purpose, Instant now) {
        List<EmailCode> codes = jdbcTemplate.query("""
                        SELECT id, email, purpose, code_hash, expires_at, consumed_at, attempts, created_at
                        FROM captcha_email_code
                        WHERE email = ? AND purpose = ? AND consumed_at IS NULL AND expires_at > ?
                        ORDER BY id DESC LIMIT 1
                        """,
                (rs, rowNum) -> new EmailCode(
                        rs.getLong("id"), rs.getString("email"), rs.getString("purpose"),
                        rs.getString("code_hash"), rs.getTimestamp("expires_at").toInstant(),
                        rs.getTimestamp("consumed_at") == null ? null : rs.getTimestamp("consumed_at").toInstant(),
                        rs.getInt("attempts"), rs.getTimestamp("created_at").toInstant()),
                email, purpose, Timestamp.from(now));
        return codes.stream().findFirst();
    }

    public void incrementAttempts(long id) {
        jdbcTemplate.update("UPDATE captcha_email_code SET attempts = attempts + 1 WHERE id = ?", id);
    }

    public void consume(long id, Instant at) {
        jdbcTemplate.update("UPDATE captcha_email_code SET consumed_at = ? WHERE id = ? AND consumed_at IS NULL",
                Timestamp.from(at), id);
    }

    public long countByEmailSince(String email, Instant since) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_email_code WHERE email = ? AND created_at >= ?",
                Long.class, email, Timestamp.from(since));
        return count == null ? 0 : count;
    }

    public long countByIpSince(String ip, Instant since) {
        if (ip == null || ip.isBlank()) {
            return 0;
        }
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_email_code WHERE request_ip = ? AND created_at >= ?",
                Long.class, ip, Timestamp.from(since));
        return count == null ? 0 : count;
    }

    public Optional<Instant> lastSentAt(String email, String purpose) {
        List<Timestamp> values = jdbcTemplate.queryForList("""
                        SELECT created_at FROM captcha_email_code
                        WHERE email = ? AND purpose = ?
                        ORDER BY id DESC LIMIT 1
                        """, Timestamp.class, email, purpose);
        return values.isEmpty() || values.get(0) == null
                ? Optional.empty() : Optional.of(values.get(0).toInstant());
    }

    public void deleteOlderThan(Instant cutoff) {
        jdbcTemplate.update("DELETE FROM captcha_email_code WHERE created_at < ?",
                Timestamp.from(cutoff));
    }
}
