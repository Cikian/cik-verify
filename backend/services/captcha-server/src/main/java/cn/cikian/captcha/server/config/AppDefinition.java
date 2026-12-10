package cn.cikian.captcha.server.config;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * <p>
 * 单个接入应用的不可变配置；toString 不包含任何 secret
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public final class AppDefinition {

    private final String appId;
    private final boolean enabled;
    private final Set<String> allowedTypes;
    private final String defaultType;
    private final QuotaLimits quotas;
    private final List<String> allowedIps;
    private final int ticketTtlSeconds;
    private final String appSecret;
    private final String previousSecret;
    private final Instant previousSecretExpiresAt;
    private final String appName;
    private final Long ownerUserId;
    private final String ownerEmail;
    private final String planCode;

    public AppDefinition(String appId, boolean enabled, Set<String> allowedTypes, String defaultType,
                         QuotaLimits quotas, List<String> allowedIps, int ticketTtlSeconds,
                         String appSecret, String previousSecret, Instant previousSecretExpiresAt) {
        this(appId, enabled, allowedTypes, defaultType, quotas, allowedIps, ticketTtlSeconds,
                appSecret, previousSecret, previousSecretExpiresAt, null, null, null, null);
    }

    public AppDefinition(String appId, boolean enabled, Set<String> allowedTypes, String defaultType,
                         QuotaLimits quotas, List<String> allowedIps, int ticketTtlSeconds,
                         String appSecret, String previousSecret, Instant previousSecretExpiresAt,
                         String appName, Long ownerUserId, String ownerEmail, String planCode) {
        this.appId = appId;
        this.enabled = enabled;
        this.allowedTypes = Set.copyOf(allowedTypes);
        this.defaultType = defaultType;
        this.quotas = quotas;
        this.allowedIps = List.copyOf(allowedIps);
        this.ticketTtlSeconds = ticketTtlSeconds;
        this.appSecret = appSecret;
        this.previousSecret = previousSecret;
        this.previousSecretExpiresAt = previousSecretExpiresAt;
        this.appName = appName;
        this.ownerUserId = ownerUserId;
        this.ownerEmail = ownerEmail;
        this.planCode = planCode;
    }

    public String getAppId() {
        return appId;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Set<String> getAllowedTypes() {
        return allowedTypes;
    }

    public String getDefaultType() {
        return defaultType;
    }

    public QuotaLimits getQuotas() {
        return quotas;
    }

    public List<String> getAllowedIps() {
        return allowedIps;
    }

    public int getTicketTtlSeconds() {
        return ticketTtlSeconds;
    }

    public String getAppSecret() {
        return appSecret;
    }

    public String getPreviousSecret() {
        return previousSecret;
    }

    public Instant getPreviousSecretExpiresAt() {
        return previousSecretExpiresAt;
    }

    /**
     * 应用展示名称；管理端直接创建的应用没有单独名称时回退为 appId。
     */
    public String getAppName() {
        return appName == null || appName.isBlank() ? appId : appName;
    }

    public Long getOwnerUserId() {
        return ownerUserId;
    }

    public String getOwnerEmail() {
        return ownerEmail;
    }

    public String getPlanCode() {
        return planCode;
    }

    /**
     * 应用来源：客户门户自助创建（PORTAL）或管理端创建（ADMIN）。
     */
    public String getSource() {
        return ownerUserId == null ? "ADMIN" : "PORTAL";
    }

    public boolean isSecretConfigured() {
        return appSecret != null && !appSecret.isBlank();
    }

    public boolean isPreviousSecretActive(Instant now) {
        return previousSecret != null && !previousSecret.isBlank()
                && previousSecretExpiresAt != null && previousSecretExpiresAt.isAfter(now);
    }

    /**
     * 当前可用于验签的 secret 列表（current 优先，其次未过期的 previous）
     */
    public List<String> validSecrets(Instant now) {
        List<String> result = new ArrayList<>(2);
        if (appSecret != null && !appSecret.isBlank()) {
            result.add(appSecret);
        }
        if (isPreviousSecretActive(now)) {
            result.add(previousSecret);
        }
        return result;
    }

    public AppDefinition withEnabled(boolean value) {
        if (value == enabled) {
            return this;
        }
        return new AppDefinition(appId, value, allowedTypes, defaultType, quotas, allowedIps,
                ticketTtlSeconds, appSecret, previousSecret, previousSecretExpiresAt,
                appName, ownerUserId, ownerEmail, planCode);
    }

    @Override
    public String toString() {
        return "AppDefinition{appId='" + appId + "', name='" + getAppName() + "', enabled=" + enabled
                + ", allowedTypes=" + allowedTypes + ", defaultType='" + defaultType + "'}";
    }

    /**
     * <p>
     * 应用级配额：分钟级 challenge/verify + 日级 challenge
     * </p>
     */
    public static final class QuotaLimits {

        private final int challengePerMinute;
        private final int verifyPerMinute;
        private final int challengePerDay;

        public QuotaLimits(int challengePerMinute, int verifyPerMinute, int challengePerDay) {
            this.challengePerMinute = challengePerMinute;
            this.verifyPerMinute = verifyPerMinute;
            this.challengePerDay = challengePerDay;
        }

        public int getChallengePerMinute() {
            return challengePerMinute;
        }

        public int getVerifyPerMinute() {
            return verifyPerMinute;
        }

        public int getChallengePerDay() {
            return challengePerDay;
        }
    }
}
