package cn.cikian.captcha.server.web;

import cn.cikian.captcha.server.config.AppDefinition;

import java.util.List;

/**
 * <p>
 * 管理面返回视图：全部为脱敏数据，不包含 secret
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public final class AdminViews {

    private AdminViews() {
    }

    public record Overview(String version, String startedAt, long uptimeSeconds, String serverTime,
                           int appCount, long enabledAppCount, String redisStatus) {
    }

    public record App(String appId, String name, boolean enabled, List<String> allowedTypes, String defaultType,
                      Quota quotas, List<String> allowedIps, int ticketTtlSeconds,
                      boolean secretConfigured, String previousSecretActiveUntil,
                      Long ownerUserId, String ownerEmail, String planCode, String source) {

        public static App from(AppDefinition definition) {
            return new App(definition.getAppId(), definition.getAppName(), definition.isEnabled(),
                    definition.getAllowedTypes().stream().sorted().toList(),
                    definition.getDefaultType(),
                    new Quota(definition.getQuotas().getChallengePerMinute(),
                            definition.getQuotas().getVerifyPerMinute(),
                            definition.getQuotas().getChallengePerDay()),
                    definition.getAllowedIps(), definition.getTicketTtlSeconds(),
                    definition.isSecretConfigured(),
                    definition.getPreviousSecretExpiresAt() == null
                            ? null : definition.getPreviousSecretExpiresAt().toString(),
                    definition.getOwnerUserId(), definition.getOwnerEmail(),
                    definition.getPlanCode(), definition.getSource());
        }
    }

    public record Quota(int challengePerMinute, int verifyPerMinute, int challengePerDay) {
    }

    public record Toggle(String appId, boolean enabled, boolean persisted) {
    }

    public record CreatedApp(App app, String secret) {
    }

    public record Reload(int appCount, String reloadedAt) {
    }

    public record RotateSecret(String appId, String secret, String secretType, String createdAt,
                               String previousSecretExpiresAt) {
    }

    public record Usage(String appId, List<UsageItem> items) {
    }

    public record UsageItem(String date, long challenge, long verify) {
    }

    public record Resource(long id, String captchaType, String storageType, String originalName,
                           String contentType, long sizeBytes, Integer width, Integer height,
                           String tag, boolean enabled, String publicUrl, String createdAt) {
    }

    public record ResourceSettings(String ossThumbnailSuffix) {
    }
}
