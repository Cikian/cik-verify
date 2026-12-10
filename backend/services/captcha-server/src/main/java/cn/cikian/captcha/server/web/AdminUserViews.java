package cn.cikian.captcha.server.web;

import java.util.List;

/**
 * <p>
 * 管理面客户用户视图：不包含密码摘要等敏感字段
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class AdminUserViews {

    private AdminUserViews() {
    }

    public record User(long id, String email, String nickname, String planCode, String planName,
                       String status, boolean emailVerified, int appCount,
                       String createdAt, String lastLoginAt) {
    }

    public record UserApp(String appId, String name, boolean enabled, String planCode,
                          String createdAt) {
    }

    public record UserDetail(User user, List<UserApp> apps) {
    }

    public record UserPlanChange(User user, int syncedApps) {
    }
}
