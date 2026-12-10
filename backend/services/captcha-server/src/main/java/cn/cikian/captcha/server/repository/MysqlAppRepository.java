package cn.cikian.captcha.server.repository;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.config.AppDefinition;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * <p>
 * MySQL 应用注册表：读取、创建、更新、删除应用，支持启停与密钥轮换
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Repository
public class MysqlAppRepository implements AppRepository {

    private final JdbcTemplate jdbcTemplate;

    public MysqlAppRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<AppDefinition> loadAll() {
        Map<String, Set<String>> types = new LinkedHashMap<>();
        jdbcTemplate.query("SELECT app_id, captcha_type FROM captcha_app_type ORDER BY app_id, captcha_type",
                rs -> {
                    types.computeIfAbsent(rs.getString("app_id"), key -> new LinkedHashSet<>())
                            .add(rs.getString("captcha_type"));
                });

        Map<String, List<String>> ips = new LinkedHashMap<>();
        jdbcTemplate.query("SELECT app_id, cidr FROM captcha_app_ip ORDER BY app_id, cidr",
                rs -> {
                    ips.computeIfAbsent(rs.getString("app_id"), key -> new ArrayList<>())
                            .add(rs.getString("cidr"));
                });

        List<AppDefinition> apps = new ArrayList<>();
        jdbcTemplate.query("""
                        SELECT a.app_id, a.enabled, a.default_type, a.ticket_ttl_seconds, a.app_secret,
                               a.previous_secret, a.previous_secret_expires_at,
                               a.challenge_per_minute, a.verify_per_minute, a.challenge_per_day,
                               a.app_name, a.owner_user_id, a.plan_code, u.email AS owner_email
                        FROM captcha_app a
                        LEFT JOIN captcha_user u ON u.id = a.owner_user_id
                        ORDER BY a.app_id
                        """,
                rs -> {
                    String appId = rs.getString("app_id");
                    Timestamp previousExpires = rs.getTimestamp("previous_secret_expires_at");
                    long ownerUserId = rs.getLong("owner_user_id");
                    Long owner = rs.wasNull() ? null : ownerUserId;
                    apps.add(new AppDefinition(
                            appId,
                            rs.getBoolean("enabled"),
                            types.getOrDefault(appId, Set.of()),
                            rs.getString("default_type"),
                            new AppDefinition.QuotaLimits(
                                    rs.getInt("challenge_per_minute"),
                                    rs.getInt("verify_per_minute"),
                                    rs.getInt("challenge_per_day")),
                            ips.getOrDefault(appId, List.of()),
                            rs.getInt("ticket_ttl_seconds"),
                            rs.getString("app_secret"),
                            rs.getString("previous_secret"),
                            previousExpires == null ? null : previousExpires.toInstant(),
                            rs.getString("app_name"),
                            owner,
                            rs.getString("owner_email"),
                            rs.getString("plan_code")));
                });
        return apps;
    }

    @Override
    @Transactional
    public void create(AppDefinition app) {
        try {
            jdbcTemplate.update("""
                            INSERT INTO captcha_app
                                (app_id, enabled, default_type, ticket_ttl_seconds, app_secret,
                                 challenge_per_minute, verify_per_minute, challenge_per_day,
                                 app_name, owner_user_id, plan_code)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                    app.getAppId(), app.isEnabled() ? 1 : 0, app.getDefaultType(),
                    app.getTicketTtlSeconds(), app.getAppSecret(),
                    app.getQuotas().getChallengePerMinute(),
                    app.getQuotas().getVerifyPerMinute(),
                    app.getQuotas().getChallengePerDay(),
                    app.getAppName(), app.getOwnerUserId(), app.getPlanCode());
        } catch (DuplicateKeyException e) {
            throw ApiException.invalidParam("应用已存在: " + app.getAppId());
        }
        insertTypes(app);
        insertIps(app);
    }

    @Override
    @Transactional
    public void update(AppDefinition app) {
        int updated = jdbcTemplate.update("""
                        UPDATE captcha_app
                        SET enabled = ?,
                            default_type = ?,
                            ticket_ttl_seconds = ?,
                            challenge_per_minute = ?,
                            verify_per_minute = ?,
                            challenge_per_day = ?,
                            updated_at = CURRENT_TIMESTAMP
                        WHERE app_id = ?
                        """,
                app.isEnabled() ? 1 : 0, app.getDefaultType(), app.getTicketTtlSeconds(),
                app.getQuotas().getChallengePerMinute(),
                app.getQuotas().getVerifyPerMinute(),
                app.getQuotas().getChallengePerDay(),
                app.getAppId());
        if (updated == 0) {
            throw ApiException.invalidParam("应用不存在: " + app.getAppId());
        }
        jdbcTemplate.update("DELETE FROM captcha_app_type WHERE app_id = ?", app.getAppId());
        jdbcTemplate.update("DELETE FROM captcha_app_ip WHERE app_id = ?", app.getAppId());
        insertTypes(app);
        insertIps(app);
    }

    @Override
    @Transactional
    public void delete(String appId) {
        int deleted = jdbcTemplate.update("DELETE FROM captcha_app WHERE app_id = ?", appId);
        if (deleted == 0) {
            throw ApiException.invalidParam("应用不存在: " + appId);
        }
    }

    private void insertTypes(AppDefinition app) {
        for (String type : app.getAllowedTypes()) {
            jdbcTemplate.update("INSERT INTO captcha_app_type (app_id, captcha_type) VALUES (?, ?)",
                    app.getAppId(), type);
        }
    }

    private void insertIps(AppDefinition app) {
        for (String cidr : app.getAllowedIps()) {
            jdbcTemplate.update("INSERT INTO captcha_app_ip (app_id, cidr) VALUES (?, ?)",
                    app.getAppId(), cidr);
        }
    }

    @Override
    public void updateEnabled(String appId, boolean enabled) {
        int updated = jdbcTemplate.update(
                "UPDATE captcha_app SET enabled = ?, updated_at = CURRENT_TIMESTAMP WHERE app_id = ?",
                enabled ? 1 : 0, appId);
        if (updated == 0) {
            throw ApiException.invalidParam("应用不存在: " + appId);
        }
    }

    @Override
    public void rotateSecret(String appId, String newSecret, Instant previousSecretExpiresAt) {
        int updated = jdbcTemplate.update("""
                        UPDATE captcha_app
                        SET previous_secret = app_secret,
                            previous_secret_expires_at = ?,
                            app_secret = ?,
                            updated_at = CURRENT_TIMESTAMP
                        WHERE app_id = ?
                        """,
                Timestamp.from(previousSecretExpiresAt), newSecret, appId);
        if (updated == 0) {
            throw ApiException.invalidParam("应用不存在: " + appId);
        }
    }

    @Override
    @Transactional
    public void updateProvisioning(String appId, Set<String> allowedTypes, String defaultType,
                                   AppDefinition.QuotaLimits quotas, int ticketTtlSeconds,
                                   String planCode) {
        int updated = jdbcTemplate.update("""
                        UPDATE captcha_app
                        SET default_type = ?,
                            ticket_ttl_seconds = ?,
                            challenge_per_minute = ?,
                            verify_per_minute = ?,
                            challenge_per_day = ?,
                            plan_code = ?,
                            updated_at = CURRENT_TIMESTAMP
                        WHERE app_id = ?
                        """,
                defaultType, ticketTtlSeconds, quotas.getChallengePerMinute(),
                quotas.getVerifyPerMinute(), quotas.getChallengePerDay(), planCode, appId);
        if (updated == 0) {
            return;
        }
        jdbcTemplate.update("DELETE FROM captcha_app_type WHERE app_id = ?", appId);
        for (String type : allowedTypes) {
            jdbcTemplate.update("INSERT INTO captcha_app_type (app_id, captcha_type) VALUES (?, ?)",
                    appId, type);
        }
    }
}
