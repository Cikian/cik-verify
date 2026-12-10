package cn.cikian.captcha.server.service;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.config.AppRegistry;
import cn.cikian.captcha.server.portal.domain.PageResult;
import cn.cikian.captcha.server.portal.domain.Plan;
import cn.cikian.captcha.server.portal.domain.PortalUser;
import cn.cikian.captcha.server.portal.repository.UserRepository;
import cn.cikian.captcha.server.portal.service.PlanService;
import cn.cikian.captcha.server.web.AdminTime;
import cn.cikian.captcha.server.web.AdminUserViews;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * <p>
 * 管理面客户用户：分页检索、详情、启停与套餐切换（不返回密码摘要）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Service
public class AdminUserService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String STATUS_ACTIVE = PortalUser.STATUS_ACTIVE;
    private static final String STATUS_DISABLED = PortalUser.STATUS_DISABLED;

    private final UserRepository userRepository;
    private final PlanService planService;
    private final AppRegistry appRegistry;
    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    public AdminUserService(UserRepository userRepository, PlanService planService,
                            AppRegistry appRegistry, JdbcTemplate jdbcTemplate, Clock clock) {
        this.userRepository = userRepository;
        this.planService = planService;
        this.appRegistry = appRegistry;
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
    }

    public PageResult<AdminUserViews.User> list(String keyword, String planCode, String status,
                                                int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
        String normalizedStatus = normalizeStatus(status);
        String normalizedPlan = normalizePlanCode(planCode);
        long total = userRepository.count(keyword, normalizedPlan, normalizedStatus);
        List<PortalUser> users = total == 0 ? List.of()
                : userRepository.search(keyword, normalizedPlan, normalizedStatus,
                (safePage - 1) * safeSize, safeSize);
        Map<Long, Integer> appCounts = userRepository.countAppsByUser();
        Map<String, String> planNames = planNames();
        List<AdminUserViews.User> items = users.stream()
                .map(user -> toView(user, appCounts.getOrDefault(user.id(), 0), planNames))
                .toList();
        return new PageResult<>(items, safePage, safeSize, total);
    }

    public AdminUserViews.UserDetail detail(long id) {
        PortalUser user = require(id);
        Map<String, Instant> createdAt = appCreatedAt(id);
        List<AdminUserViews.UserApp> apps = appRegistry.snapshot().stream()
                .filter(app -> app.getOwnerUserId() != null && app.getOwnerUserId() == id)
                .map(app -> new AdminUserViews.UserApp(app.getAppId(), app.getAppName(),
                        app.isEnabled(), app.getPlanCode(),
                        AdminTime.format(createdAt.get(app.getAppId()), clock)))
                .toList();
        return new AdminUserViews.UserDetail(toView(user, apps.size(), planNames()), apps);
    }

    public AdminUserViews.User setEnabled(long id, boolean enabled) {
        PortalUser user = require(id);
        userRepository.updateStatus(user.id(), enabled ? STATUS_ACTIVE : STATUS_DISABLED);
        PortalUser updated = require(id);
        return toView(updated, appCount(updated.id()), planNames());
    }

    public AdminUserViews.UserPlanChange changePlan(long id, String planCode) {
        PortalUser user = require(id);
        String code = normalizePlanCode(planCode);
        if (code == null) {
            throw ApiException.invalidParam("planCode 不能为空");
        }
        Plan plan = planService.require(code);
        userRepository.updatePlan(user.id(), plan.code());
        int syncedApps = planService.syncUserApps(user.id(), plan);
        PortalUser updated = require(id);
        return new AdminUserViews.UserPlanChange(
                toView(updated, appCount(updated.id()), planNames()), syncedApps);
    }

    private PortalUser require(long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "用户不存在: " + id));
    }

    private int appCount(long userId) {
        return userRepository.countAppsByUser().getOrDefault(userId, 0);
    }

    private AdminUserViews.User toView(PortalUser user, int appCount, Map<String, String> planNames) {
        String planCode = user.planCode();
        return new AdminUserViews.User(user.id(), user.email(), user.nickname(), planCode,
                planCode == null ? null : planNames.get(planCode), user.status(),
                user.emailVerifiedAt() != null, appCount,
                AdminTime.format(user.createdAt(), clock),
                AdminTime.format(user.lastLoginAt(), clock));
    }

    private Map<String, String> planNames() {
        Map<String, String> names = new LinkedHashMap<>();
        for (Plan plan : planService.listAll()) {
            names.put(plan.code(), plan.name());
        }
        return names;
    }

    /**
     * 一次查出该用户自助应用的创建时间，避免逐个应用查询
     */
    private Map<String, Instant> appCreatedAt(long userId) {
        Map<String, Instant> createdAt = new LinkedHashMap<>();
        jdbcTemplate.query("SELECT app_id, created_at FROM captcha_app WHERE owner_user_id = ?",
                rs -> {
                    Timestamp timestamp = rs.getTimestamp("created_at");
                    createdAt.put(rs.getString("app_id"),
                            timestamp == null ? null : timestamp.toInstant());
                }, userId);
        return createdAt;
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!STATUS_ACTIVE.equals(normalized) && !STATUS_DISABLED.equals(normalized)) {
            throw ApiException.invalidParam("status 只能是 ACTIVE 或 DISABLED");
        }
        return normalized;
    }

    private String normalizePlanCode(String planCode) {
        if (planCode == null || planCode.isBlank()) {
            return null;
        }
        return planCode.trim().toUpperCase(Locale.ROOT);
    }
}
