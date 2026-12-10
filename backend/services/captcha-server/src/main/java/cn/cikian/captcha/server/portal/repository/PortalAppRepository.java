package cn.cikian.captcha.server.portal.repository;

import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.config.AppDefinition;
import cn.cikian.captcha.server.portal.common.PortalApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * <p>
 * 门户自助应用持久化：按归属用户读取（含创建/更新时间），修改名称与统计数量；
 * 不返回也不修改任何 secret
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Repository
public class PortalAppRepository {

    private final JdbcTemplate jdbcTemplate;

    public PortalAppRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<AppRow> listByOwner(long ownerUserId) {
        Map<String, Set<String>> types = loadTypesByOwner(ownerUserId);
        return jdbcTemplate.query("""
                        SELECT app_id, app_name, enabled, default_type, ticket_ttl_seconds, plan_code,
                               challenge_per_minute, verify_per_minute, challenge_per_day,
                               owner_user_id, created_at, updated_at
                        FROM captcha_app
                        WHERE owner_user_id = ?
                        ORDER BY created_at DESC, id DESC
                        """,
                (rs, rowNum) -> mapRow(rs, types.getOrDefault(rs.getString("app_id"), Set.of())),
                ownerUserId);
    }

    public Optional<AppRow> findOwned(String appId, long ownerUserId) {
        if (appId == null || appId.isBlank()) {
            return Optional.empty();
        }
        Set<String> types = new LinkedHashSet<>(jdbcTemplate.queryForList("""
                        SELECT captcha_type FROM captcha_app_type WHERE app_id = ? ORDER BY captcha_type
                        """, String.class, appId));
        List<AppRow> rows = jdbcTemplate.query("""
                        SELECT app_id, app_name, enabled, default_type, ticket_ttl_seconds, plan_code,
                               challenge_per_minute, verify_per_minute, challenge_per_day,
                               owner_user_id, created_at, updated_at
                        FROM captcha_app
                        WHERE app_id = ? AND owner_user_id = ?
                        """,
                (rs, rowNum) -> mapRow(rs, types), appId, ownerUserId);
        return rows.stream().findFirst();
    }

    public int countByOwner(long ownerUserId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_app WHERE owner_user_id = ?", Integer.class, ownerUserId);
        return count == null ? 0 : count;
    }

    public boolean exists(String appId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_app WHERE app_id = ?", Integer.class, appId);
        return count != null && count > 0;
    }

    /**
     * 仅允许改名；名称与归属用户同时匹配才更新
     */
    public void rename(String appId, long ownerUserId, String name) {
        int updated = jdbcTemplate.update("""
                        UPDATE captcha_app
                        SET app_name = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE app_id = ? AND owner_user_id = ?
                        """, name, appId, ownerUserId);
        if (updated == 0) {
            throw new PortalApiException(ErrorCode.RESOURCE_NOT_FOUND,
                    ErrorCode.RESOURCE_NOT_FOUND.getDefaultMessage(), null);
        }
    }

    private Map<String, Set<String>> loadTypesByOwner(long ownerUserId) {
        Map<String, Set<String>> types = new LinkedHashMap<>();
        jdbcTemplate.query("""
                        SELECT t.app_id, t.captcha_type
                        FROM captcha_app_type t
                        JOIN captcha_app a ON a.app_id = t.app_id
                        WHERE a.owner_user_id = ?
                        ORDER BY t.app_id, t.captcha_type
                        """,
                rs -> {
                    types.computeIfAbsent(rs.getString("app_id"), key -> new LinkedHashSet<>())
                            .add(rs.getString("captcha_type"));
                }, ownerUserId);
        return types;
    }

    private static AppRow mapRow(java.sql.ResultSet rs, Set<String> types) throws java.sql.SQLException {
        Timestamp created = rs.getTimestamp("created_at");
        Timestamp updated = rs.getTimestamp("updated_at");
        return new AppRow(
                rs.getString("app_id"),
                rs.getString("app_name"),
                rs.getBoolean("enabled"),
                types,
                rs.getString("default_type"),
                new AppDefinition.QuotaLimits(rs.getInt("challenge_per_minute"),
                        rs.getInt("verify_per_minute"), rs.getInt("challenge_per_day")),
                rs.getInt("ticket_ttl_seconds"),
                rs.getString("plan_code"),
                rs.getLong("owner_user_id"),
                created == null ? null : created.toInstant(),
                updated == null ? null : updated.toInstant());
    }

    /**
     * 门户应用行（不含 secret）
     */
    public record AppRow(String appId, String appName, boolean enabled, Set<String> allowedTypes,
                         String defaultType, AppDefinition.QuotaLimits quotas, int ticketTtlSeconds,
                         String planCode, long ownerUserId, Instant createdAt, Instant updatedAt) {

        public String displayName() {
            return appName == null || appName.isBlank() ? appId : appName;
        }
    }
}
