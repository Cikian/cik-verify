package cn.cikian.captcha.server.portal.repository;

import cn.cikian.captcha.server.config.AppDefinition;
import cn.cikian.captcha.server.portal.domain.Plan;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * <p>
 * 套餐持久化：套餐主体 + 可用验证码类型
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Repository
public class PlanRepository {

    private final JdbcTemplate jdbcTemplate;

    public PlanRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<Plan> findAll() {
        Map<String, Set<String>> types = loadTypes();
        List<Plan> plans = new ArrayList<>();
        jdbcTemplate.query("""
                        SELECT plan_code, plan_name, description, max_apps, ticket_ttl_seconds,
                               challenge_per_minute, verify_per_minute, challenge_per_day,
                               enabled, sort_order, builtin
                        FROM captcha_plan
                        ORDER BY sort_order, plan_code
                        """,
                rs -> {
                    String code = rs.getString("plan_code");
                    plans.add(new Plan(code, rs.getString("plan_name"), rs.getString("description"),
                            rs.getInt("max_apps"), rs.getInt("ticket_ttl_seconds"),
                            new AppDefinition.QuotaLimits(rs.getInt("challenge_per_minute"),
                                    rs.getInt("verify_per_minute"), rs.getInt("challenge_per_day")),
                            types.getOrDefault(code, Set.of()),
                            rs.getBoolean("enabled"), rs.getInt("sort_order"), rs.getBoolean("builtin")));
                });
        return plans;
    }

    public Optional<Plan> find(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        Set<String> types = loadTypes().getOrDefault(code, Set.of());
        List<Plan> plans = jdbcTemplate.query("""
                        SELECT plan_code, plan_name, description, max_apps, ticket_ttl_seconds,
                               challenge_per_minute, verify_per_minute, challenge_per_day,
                               enabled, sort_order, builtin
                        FROM captcha_plan WHERE plan_code = ?
                        """,
                (rs, rowNum) -> new Plan(rs.getString("plan_code"), rs.getString("plan_name"),
                        rs.getString("description"), rs.getInt("max_apps"),
                        rs.getInt("ticket_ttl_seconds"),
                        new AppDefinition.QuotaLimits(rs.getInt("challenge_per_minute"),
                                rs.getInt("verify_per_minute"), rs.getInt("challenge_per_day")),
                        types, rs.getBoolean("enabled"), rs.getInt("sort_order"),
                        rs.getBoolean("builtin")),
                code);
        return plans.stream().findFirst();
    }

    @Transactional
    public void create(Plan plan) {
        jdbcTemplate.update("""
                        INSERT INTO captcha_plan
                            (plan_code, plan_name, description, max_apps, ticket_ttl_seconds,
                             challenge_per_minute, verify_per_minute, challenge_per_day,
                             enabled, sort_order, builtin)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                plan.code(), plan.name(), plan.description(), plan.maxApps(),
                plan.ticketTtlSeconds(), plan.quotas().getChallengePerMinute(),
                plan.quotas().getVerifyPerMinute(), plan.quotas().getChallengePerDay(),
                plan.enabled() ? 1 : 0, plan.sortOrder(), plan.builtin() ? 1 : 0);
        saveTypes(plan.code(), plan.allowedTypes());
    }

    @Transactional
    public void update(Plan plan) {
        jdbcTemplate.update("""
                        UPDATE captcha_plan
                        SET plan_name = ?, description = ?, max_apps = ?, ticket_ttl_seconds = ?,
                            challenge_per_minute = ?, verify_per_minute = ?, challenge_per_day = ?,
                            enabled = ?, sort_order = ?, updated_at = CURRENT_TIMESTAMP
                        WHERE plan_code = ?
                        """,
                plan.name(), plan.description(), plan.maxApps(), plan.ticketTtlSeconds(),
                plan.quotas().getChallengePerMinute(), plan.quotas().getVerifyPerMinute(),
                plan.quotas().getChallengePerDay(), plan.enabled() ? 1 : 0, plan.sortOrder(),
                plan.code());
        jdbcTemplate.update("DELETE FROM captcha_plan_type WHERE plan_code = ?", plan.code());
        saveTypes(plan.code(), plan.allowedTypes());
    }

    public void setEnabled(String code, boolean enabled) {
        jdbcTemplate.update("UPDATE captcha_plan SET enabled = ? WHERE plan_code = ?",
                enabled ? 1 : 0, code);
    }

    public void delete(String code) {
        jdbcTemplate.update("DELETE FROM captcha_plan WHERE plan_code = ?", code);
    }

    public int countUsers(String planCode) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_user WHERE plan_code = ?", Integer.class, planCode);
        return count == null ? 0 : count;
    }

    public int countApps(String planCode) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_app WHERE plan_code = ?", Integer.class, planCode);
        return count == null ? 0 : count;
    }

    private Map<String, Set<String>> loadTypes() {
        Map<String, Set<String>> types = new LinkedHashMap<>();
        jdbcTemplate.query("SELECT plan_code, captcha_type FROM captcha_plan_type ORDER BY plan_code, captcha_type",
                rs -> {
                    types.computeIfAbsent(rs.getString("plan_code"), key -> new LinkedHashSet<>())
                            .add(rs.getString("captcha_type"));
                });
        return types;
    }

    private void saveTypes(String code, Set<String> types) {
        for (String type : types) {
            jdbcTemplate.update("INSERT INTO captcha_plan_type (plan_code, captcha_type) VALUES (?, ?)",
                    code, type);
        }
    }
}
