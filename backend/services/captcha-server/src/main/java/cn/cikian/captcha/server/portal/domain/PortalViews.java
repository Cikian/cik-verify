package cn.cikian.captcha.server.portal.domain;

import cn.cikian.captcha.server.config.AppDefinition;

import java.util.List;

/**
 * <p>
 * 门户对外视图：字段名严格对应《用户端接口文档 v1》，永不包含 secret/密码/验证码明文
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class PortalViews {

    private PortalViews() {
    }

    /** 应用配额 */
    public record Quota(int challengePerMinute, int verifyPerMinute, int challengePerDay) {

        public static Quota from(AppDefinition.QuotaLimits limits) {
            return new Quota(limits.getChallengePerMinute(), limits.getVerifyPerMinute(),
                    limits.getChallengePerDay());
        }
    }

    /** 登录/注册返回的精简套餐 */
    public record PlanRef(String code, String name) {
    }

    /** me 接口返回的套餐详情 */
    public record PlanSummary(String code, String name, String description, int maxApps,
                              List<String> allowedTypes, Quota quotas, int ticketTtlSeconds) {
    }

    /** 公开 meta 返回的套餐（字段与接口契约 2.1 一致） */
    public record PlanPublic(String code, String name, String description, int maxApps,
                             List<String> allowedTypes, Quota quotas, int ticketTtlSeconds,
                             boolean current) {
    }

    public record UserBrief(long id, String email, String nickname, PlanRef plan, String createdAt) {
    }

    public record UserProfile(long id, String email, String nickname, PlanSummary plan,
                              String createdAt, String lastLoginAt, boolean emailVerified) {
    }

    public record AuthResult(UserBrief user, String sessionExpiresAt) {
    }

    public record Me(UserProfile user, int appCount, String sessionExpiresAt) {
    }

    public record ServiceInfo(String name, String version, String supportEmail, String docsPath) {
    }

    public record CaptchaType(String type, String name, String description) {
    }

    public record Meta(ServiceInfo service, List<CaptchaType> captchaTypes, List<PlanPublic> plans) {
    }

    public record UsageToday(long challenge, long verify) {
    }

    public record App(String appId, String name, boolean enabled, List<String> allowedTypes,
                      String defaultType, Quota quotas, int ticketTtlSeconds, String planCode,
                      String createdAt, String updatedAt, UsageToday usageToday) {
    }

    public record CreatedApp(App app, String secret) {
    }

    public record RotatedSecret(String appId, String secret, String secretType, String createdAt,
                                String previousSecretExpiresAt) {
    }

    public record DailyUsage(String date, long challenge, long verify) {
    }

    public record AppUsage(String appId, List<DailyUsage> items) {
    }

    public record Audit(String action, String actionLabel, String target, String ip, String createdAt) {
    }

    public record EmailCodeResult(int expiresInSeconds, int resendAfterSeconds) {
    }
}
