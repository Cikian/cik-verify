package cn.cikian.captcha.server.web;

import java.util.List;

/**
 * <p>
 * 管理面套餐视图：套餐策略 + 使用统计
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class AdminPlanViews {

    private AdminPlanViews() {
    }

    public record Quota(int challengePerMinute, int verifyPerMinute, int challengePerDay) {
    }

    public record Plan(String code, String name, String description, int maxApps,
                       List<String> allowedTypes, Quota quotas, int ticketTtlSeconds,
                       boolean enabled, int sortOrder, int userCount, int appCount,
                       boolean builtin) {
    }

    public record PlanUpdate(Plan plan, int syncedApps) {
    }
}
