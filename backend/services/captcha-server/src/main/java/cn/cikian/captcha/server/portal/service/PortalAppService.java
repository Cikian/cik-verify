package cn.cikian.captcha.server.portal.service;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.config.AppDefinition;
import cn.cikian.captcha.server.config.AppRegistry;
import cn.cikian.captcha.server.portal.common.PortalApiException;
import cn.cikian.captcha.server.portal.common.PortalCaptchaTypes;
import cn.cikian.captcha.server.portal.common.PortalTime;
import cn.cikian.captcha.server.portal.common.PortalValidators;
import cn.cikian.captcha.server.portal.config.PortalProperties;
import cn.cikian.captcha.server.portal.domain.Plan;
import cn.cikian.captcha.server.portal.domain.PortalUser;
import cn.cikian.captcha.server.portal.domain.PortalViews;
import cn.cikian.captcha.server.portal.repository.PortalAppRepository;
import cn.cikian.captcha.server.repository.AppRepository;
import cn.cikian.captcha.server.service.UsageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * <p>
 * 门户应用自助管理：列出/创建/改名/启停/删除/轮换密钥/用量；
 * 严格按归属用户隔离，secret 只在创建与轮换响应中出现一次
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Service
public class PortalAppService {

    private static final Logger log = LoggerFactory.getLogger(PortalAppService.class);

    private static final Duration ROTATION_GRACE = Duration.ofDays(7);
    private static final int SECRET_BYTES = 32;
    private static final int APP_ID_ATTEMPTS = 5;
    private static final int APP_ID_MAX_LENGTH = 32;
    private static final int APP_ID_PREFIX_MAX_LENGTH = 16;
    private static final int USAGE_MAX_DAYS = 31;
    private static final String APP_ID_ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AppRegistry appRegistry;
    private final AppRepository appRepository;
    private final PortalAppRepository portalAppRepository;
    private final PlanService planService;
    private final UsageService usageService;
    private final AuditService auditService;
    private final PortalProperties properties;
    private final Clock clock;

    public PortalAppService(AppRegistry appRegistry, AppRepository appRepository,
                            PortalAppRepository portalAppRepository, PlanService planService,
                            UsageService usageService, AuditService auditService,
                            PortalProperties properties, Clock clock) {
        this.appRegistry = appRegistry;
        this.appRepository = appRepository;
        this.portalAppRepository = portalAppRepository;
        this.planService = planService;
        this.usageService = usageService;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
    }

    public List<PortalViews.App> list(PortalUser user) {
        return portalAppRepository.listByOwner(user.id()).stream().map(this::view).toList();
    }

    public PortalViews.App get(PortalUser user, String appId) {
        return view(requireOwned(user, appId));
    }

    public PortalViews.CreatedApp create(PortalUser user, String name, String ip) {
        Plan plan = planService.requireEnabled(user.planCode());
        String normalizedName = PortalValidators.requireAppName(name, properties.getAppNameMaxLength());
        int currentCount = portalAppRepository.countByOwner(user.id());
        if (currentCount >= plan.maxApps()) {
            throw PortalApiException.appLimitReached(plan.maxApps());
        }
        List<String> allowedTypes = PortalCaptchaTypes.canonicalOrder(plan.allowedTypes());
        if (allowedTypes.isEmpty()) {
            throw new ApiException(ErrorCode.PLAN_UNAVAILABLE, "当前套餐未配置可用验证码类型");
        }
        String secret = randomSecret();
        String appId = generateAppId();
        AppDefinition app = new AppDefinition(appId, true, new LinkedHashSet<>(allowedTypes),
                PortalCaptchaTypes.defaultType(allowedTypes), plan.quotas(), List.of(),
                plan.ticketTtlSeconds(), secret, null, null, normalizedName, user.id(),
                user.email(), plan.code());
        appRegistry.validate(app);
        appRepository.create(app);
        appRegistry.reload();
        PortalAppRepository.AppRow row = requireOwned(user, appId);
        auditService.recordUser(user.id(), user.email(), AuditAction.APP_CREATE, appId,
                "name=" + normalizedName, ip);
        log.info("portal_app_created userId={} appId={} clientIp={}", user.id(), appId, ip);
        return new PortalViews.CreatedApp(view(row), secret);
    }

    public PortalViews.App rename(PortalUser user, String appId, String name, String ip) {
        PortalAppRepository.AppRow row = requireOwned(user, appId);
        String normalizedName = PortalValidators.requireAppName(name, properties.getAppNameMaxLength());
        portalAppRepository.rename(appId, user.id(), normalizedName);
        appRegistry.reload();
        auditService.recordUser(user.id(), user.email(), AuditAction.APP_UPDATE, appId,
                row.displayName() + " -> " + normalizedName, ip);
        return view(requireOwned(user, appId));
    }

    public PortalViews.App setEnabled(PortalUser user, String appId, boolean enabled, String ip) {
        requireOwned(user, appId);
        appRepository.updateEnabled(appId, enabled);
        appRegistry.reload();
        auditService.recordUser(user.id(), user.email(),
                enabled ? AuditAction.APP_ENABLE : AuditAction.APP_DISABLE, appId, null, ip);
        return view(requireOwned(user, appId));
    }

    /**
     * 轮换 secret：旧 secret 保留 7 天过渡，新 secret 只在此响应返回
     */
    public PortalViews.RotatedSecret rotateSecret(PortalUser user, String appId, String ip) {
        requireOwned(user, appId);
        Instant now = clock.instant();
        Instant previousExpiresAt = now.plus(ROTATION_GRACE);
        String secret = randomSecret();
        appRepository.rotateSecret(appId, secret, previousExpiresAt);
        appRegistry.reload();
        auditService.recordUser(user.id(), user.email(), AuditAction.APP_SECRET_ROTATE, appId,
                null, ip);
        log.info("portal_app_secret_rotated userId={} appId={} clientIp={}", user.id(), appId, ip);
        return new PortalViews.RotatedSecret(appId, secret, "current", format(now),
                format(previousExpiresAt));
    }

    public void delete(PortalUser user, String appId, String ip) {
        requireOwned(user, appId);
        appRepository.delete(appId);
        appRegistry.reload();
        auditService.recordUser(user.id(), user.email(), AuditAction.APP_DELETE, appId, null, ip);
        log.info("portal_app_deleted userId={} appId={} clientIp={}", user.id(), appId, ip);
    }

    public PortalViews.AppUsage usage(PortalUser user, String appId, LocalDate from, LocalDate to) {
        requireOwned(user, appId);
        if (from == null || to == null) {
            throw ApiException.invalidParam("from/to 必填");
        }
        if (from.isAfter(to)) {
            throw ApiException.invalidParam("开始日期不能晚于结束日期");
        }
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days > USAGE_MAX_DAYS) {
            throw ApiException.invalidParam("查询范围不能超过 " + USAGE_MAX_DAYS + " 天");
        }
        List<PortalViews.DailyUsage> items;
        try {
            items = usageService.query(appId, from, to).stream()
                    .map(item -> new PortalViews.DailyUsage(item.date().toString(),
                            item.challenge(), item.verify()))
                    .toList();
        } catch (IllegalArgumentException e) {
            throw ApiException.invalidParam(e.getMessage());
        }
        return new PortalViews.AppUsage(appId, items);
    }

    private PortalAppRepository.AppRow requireOwned(PortalUser user, String appId) {
        return portalAppRepository.findOwned(appId, user.id()).orElseThrow(() ->
                new PortalApiException(ErrorCode.RESOURCE_NOT_FOUND,
                        ErrorCode.RESOURCE_NOT_FOUND.getDefaultMessage(), null));
    }

    private PortalViews.App view(PortalAppRepository.AppRow row) {
        return new PortalViews.App(
                row.appId(),
                row.displayName(),
                row.enabled(),
                PortalCaptchaTypes.canonicalOrder(row.allowedTypes()),
                row.defaultType(),
                PortalViews.Quota.from(row.quotas()),
                row.ticketTtlSeconds(),
                row.planCode(),
                format(row.createdAt()),
                format(row.updatedAt()),
                usageToday(row.appId()));
    }

    /**
     * 单日用量：Redis 不可用时降级为 0，不影响应用列表可用性
     */
    private PortalViews.UsageToday usageToday(String appId) {
        try {
            List<UsageService.DailyUsage> usages = usageService.query(appId,
                    LocalDate.now(clock), LocalDate.now(clock));
            if (usages.isEmpty()) {
                return new PortalViews.UsageToday(0, 0);
            }
            UsageService.DailyUsage today = usages.get(0);
            return new PortalViews.UsageToday(today.challenge(), today.verify());
        } catch (RuntimeException e) {
            log.warn("portal_usage_today_unavailable appId={} error={}", appId,
                    e.getClass().getSimpleName());
            return new PortalViews.UsageToday(0, 0);
        }
    }

    private String generateAppId() {
        String prefix = normalizeAppIdPrefix(properties.getAppIdPrefix());
        for (int attempt = 0; attempt < APP_ID_ATTEMPTS; attempt++) {
            String candidate = prefix + randomSuffix();
            if (candidate.length() > APP_ID_MAX_LENGTH) {
                continue;
            }
            if (appRegistry.find(candidate).isEmpty() && !portalAppRepository.exists(candidate)) {
                return candidate;
            }
        }
        throw ApiException.internal("应用标识生成失败，请重试");
    }

    private static String normalizeAppIdPrefix(String rawPrefix) {
        String value = rawPrefix == null ? "" : rawPrefix.trim().toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < value.length() && sb.length() < APP_ID_PREFIX_MAX_LENGTH; i++) {
            char c = value.charAt(i);
            boolean allowed = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-';
            if (allowed) {
                sb.append(c);
            }
        }
        String normalized = sb.toString();
        while (normalized.startsWith("-")) {
            normalized = normalized.substring(1);
        }
        return normalized.isEmpty() ? "ck" : normalized;
    }

    private static String randomSuffix() {
        StringBuilder sb = new StringBuilder(PortalValidators.APP_ID_RANDOM_LENGTH);
        for (int i = 0; i < PortalValidators.APP_ID_RANDOM_LENGTH; i++) {
            sb.append(APP_ID_ALPHABET.charAt(RANDOM.nextInt(APP_ID_ALPHABET.length())));
        }
        return sb.toString();
    }

    private static String randomSecret() {
        byte[] bytes = new byte[SECRET_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String format(Instant instant) {
        return PortalTime.iso(instant, clock.getZone());
    }
}
