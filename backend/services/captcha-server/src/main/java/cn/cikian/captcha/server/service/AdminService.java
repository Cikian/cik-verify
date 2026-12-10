package cn.cikian.captcha.server.service;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.config.AppDefinition;
import cn.cikian.captcha.server.config.AppRegistry;
import cn.cikian.captcha.server.repository.AppRepository;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * <p>
 * 管理面业务：应用增删改查、密钥生成/落库、用量查询
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Service
public class AdminService {

    private static final int SECRET_BYTES = 32;
    private static final Duration ROTATION_GRACE = Duration.ofDays(7);
    private static final int DEFAULT_CHALLENGE_PER_MINUTE = 60;
    private static final int DEFAULT_VERIFY_PER_MINUTE = 120;
    private static final int DEFAULT_CHALLENGE_PER_DAY = 20000;
    private static final int DEFAULT_TICKET_TTL = 120;

    private final AppRegistry appRegistry;
    private final AppRepository appRepository;
    private final UsageService usageService;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    public AdminService(AppRegistry appRegistry, AppRepository appRepository,
                        UsageService usageService, Clock clock) {
        this.appRegistry = appRegistry;
        this.appRepository = appRepository;
        this.usageService = usageService;
        this.clock = clock;
    }

    public AppDefinition get(String appId) {
        return appRegistry.find(appId)
                .orElseThrow(() -> ApiException.invalidParam("应用不存在: " + appId));
    }

    public CreatedApp create(AppInput input) {
        String appId = input.appId() == null ? null : input.appId().trim();
        if (appId == null || appId.isBlank()) {
            throw ApiException.invalidParam("appId 不能为空");
        }
        if (appRegistry.find(appId).isPresent()) {
            throw ApiException.invalidParam("应用已存在: " + appId);
        }
        String secret = generateSecret();
        AppDefinition app = build(appId, input, null, secret);
        appRegistry.validate(app);
        appRepository.create(app);
        appRegistry.reload();
        return new CreatedApp(app, secret);
    }

    public AppDefinition update(String appId, AppInput input) {
        AppDefinition existing = get(appId);
        AppDefinition app = build(existing.getAppId(), input, existing, existing.getAppSecret());
        appRegistry.validate(app);
        appRepository.update(app);
        appRegistry.reload();
        return app;
    }

    public void delete(String appId) {
        get(appId);
        appRepository.delete(appId);
        appRegistry.reload();
    }

    public RotateSecretResult rotateSecret(String appId) {
        AppDefinition app = get(appId);
        String secret = generateSecret();
        Instant now = clock.instant();
        Instant previousExpiresAt = now.plus(ROTATION_GRACE);
        appRepository.rotateSecret(app.getAppId(), secret, previousExpiresAt);
        appRegistry.reload();
        return new RotateSecretResult(app.getAppId(), secret, now, previousExpiresAt);
    }

    public List<UsageService.DailyUsage> usage(String appId, LocalDate from, LocalDate to) {
        get(appId);
        return usageService.query(appId, from, to);
    }

    private AppDefinition build(String appId, AppInput input, AppDefinition existing, String secret) {
        if (appId == null || appId.isBlank()) {
            throw ApiException.invalidParam("appId 不能为空");
        }
        boolean enabled = input.enabled() != null
                ? input.enabled()
                : existing == null || existing.isEnabled();
        Set<String> allowedTypes = normalizeTypes(input.allowedTypes(), existing);
        String defaultType = normalizeDefaultType(input.defaultType(), allowedTypes, existing);
        AppDefinition.QuotaLimits quotas = buildQuotas(input.quotas(), existing);
        List<String> allowedIps = normalizeIps(input.allowedIps(), existing);
        int ticketTtl = input.ticketTtlSeconds() != null
                ? input.ticketTtlSeconds()
                : existing == null ? DEFAULT_TICKET_TTL : existing.getTicketTtlSeconds();
        return new AppDefinition(appId.trim(), enabled, allowedTypes, defaultType, quotas,
                allowedIps, ticketTtl, secret,
                existing == null ? null : existing.getPreviousSecret(),
                existing == null ? null : existing.getPreviousSecretExpiresAt(),
                existing == null ? null : existing.getAppName(),
                existing == null ? null : existing.getOwnerUserId(),
                existing == null ? null : existing.getOwnerEmail(),
                existing == null ? null : existing.getPlanCode());
    }

    private Set<String> normalizeTypes(List<String> values, AppDefinition existing) {
        LinkedHashSet<String> types = new LinkedHashSet<>();
        if (values != null) {
            for (String value : values) {
                if (value != null && !value.isBlank()) {
                    types.add(value.trim().toUpperCase(Locale.ROOT));
                }
            }
        }
        if (types.isEmpty() && existing != null) {
            types.addAll(existing.getAllowedTypes());
        }
        if (types.isEmpty()) {
            throw ApiException.invalidParam("allowedTypes 不能为空");
        }
        return types;
    }

    private String normalizeDefaultType(String value, Set<String> allowedTypes, AppDefinition existing) {
        String defaultType = value == null || value.isBlank()
                ? existing == null ? allowedTypes.iterator().next() : existing.getDefaultType()
                : value.trim().toUpperCase(Locale.ROOT);
        if (!allowedTypes.contains(defaultType)) {
            throw ApiException.invalidParam("defaultType 必须在 allowedTypes 内");
        }
        return defaultType;
    }

    private AppDefinition.QuotaLimits buildQuotas(QuotaInput input, AppDefinition existing) {
        int challengePerMinute = input == null || input.challengePerMinute() == null
                ? existing == null ? DEFAULT_CHALLENGE_PER_MINUTE : existing.getQuotas().getChallengePerMinute()
                : input.challengePerMinute();
        int verifyPerMinute = input == null || input.verifyPerMinute() == null
                ? existing == null ? DEFAULT_VERIFY_PER_MINUTE : existing.getQuotas().getVerifyPerMinute()
                : input.verifyPerMinute();
        int challengePerDay = input == null || input.challengePerDay() == null
                ? existing == null ? DEFAULT_CHALLENGE_PER_DAY : existing.getQuotas().getChallengePerDay()
                : input.challengePerDay();
        return new AppDefinition.QuotaLimits(challengePerMinute, verifyPerMinute, challengePerDay);
    }

    private List<String> normalizeIps(List<String> values, AppDefinition existing) {
        List<String> result = new ArrayList<>();
        if (values != null) {
            for (String value : values) {
                if (value != null && !value.isBlank()) {
                    String cidr = value.trim();
                    if (!result.contains(cidr)) {
                        result.add(cidr);
                    }
                }
            }
        } else if (existing != null) {
            result.addAll(existing.getAllowedIps());
        }
        return result;
    }

    private String generateSecret() {
        byte[] secretBytes = new byte[SECRET_BYTES];
        secureRandom.nextBytes(secretBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(secretBytes);
    }

    public record AppInput(String appId, Boolean enabled, List<String> allowedTypes, String defaultType,
                           QuotaInput quotas, List<String> allowedIps, Integer ticketTtlSeconds) {
    }

    public record QuotaInput(Integer challengePerMinute, Integer verifyPerMinute,
                             Integer challengePerDay) {
    }

    public record CreatedApp(AppDefinition app, String secret) {
    }

    /**
     * <p>
     * 一次性返回的新 secret
     * </p>
     */
    public record RotateSecretResult(String appId, String secret, Instant createdAt,
                                     Instant previousSecretExpiresAt) {
    }
}
