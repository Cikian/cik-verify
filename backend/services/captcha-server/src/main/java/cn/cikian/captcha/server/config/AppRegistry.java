package cn.cikian.captcha.server.config;

import cn.cikian.captcha.common.constant.CaptchaTypeConstant;
import cn.cikian.captcha.server.common.ClientIpResolver;
import cn.cikian.captcha.server.repository.AppRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * <p>
 * 多租户应用注册表：从 MySQL 加载应用、校验配置、原子重载、启停与密钥轮换
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Service
public class AppRegistry {

    private static final Logger log = LoggerFactory.getLogger(AppRegistry.class);

    private static final Pattern APP_ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9_-]{2,31}$");
    private static final Set<String> KNOWN_TYPES = Set.of(
            CaptchaTypeConstant.SLIDER, CaptchaTypeConstant.ROTATE, CaptchaTypeConstant.CONCAT,
            CaptchaTypeConstant.WORD_IMAGE_CLICK, CaptchaTypeConstant.POW);

    private final CaptchaServerProperties properties;
    private final AppRepository appRepository;

    private volatile Map<String, AppDefinition> apps = Map.of();

    public AppRegistry(CaptchaServerProperties properties, AppRepository appRepository) {
        this.properties = properties;
        this.appRepository = appRepository;
    }

    @PostConstruct
    public void init() {
        Map<String, AppDefinition> loaded = loadAndValidate();
        this.apps = loaded;
        log.info("验证码应用注册表加载完成，应用数={}，启用数={}", loaded.size(), enabledCount());
    }

    public Optional<AppDefinition> find(String appId) {
        if (appId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(apps.get(appId));
    }

    public List<AppDefinition> snapshot() {
        return apps.values().stream()
                .sorted(java.util.Comparator.comparing(AppDefinition::getAppId))
                .collect(Collectors.toList());
    }

    public int size() {
        return apps.size();
    }

    public long enabledCount() {
        return apps.values().stream().filter(AppDefinition::isEnabled).count();
    }

    /**
     * 管理端写入前校验；不修改当前注册表。
     */
    public void validate(AppDefinition app) {
        validateApp(app, Instant.now());
    }

    /**
     * 原子重载 MySQL；失败保留旧配置
     */
    public synchronized int reload() {
        Map<String, AppDefinition> loaded = loadAndValidate();
        this.apps = loaded;
        log.info("验证码应用注册表重载完成，应用数={}", loaded.size());
        return loaded.size();
    }

    /**
     * 启用/禁用应用：写 MySQL 后更新内存
     */
    public synchronized boolean setEnabled(String appId, boolean enabled) {
        AppDefinition current = apps.get(appId);
        if (current == null) {
            throw cn.cikian.captcha.server.common.ApiException.invalidParam("应用不存在: " + appId);
        }
        appRepository.updateEnabled(appId, enabled);
        Map<String, AppDefinition> nextApps = new LinkedHashMap<>(apps);
        nextApps.put(appId, current.withEnabled(enabled));
        this.apps = Map.copyOf(nextApps);
        log.info("应用启停状态变更: appId={} enabled={}", appId, enabled);
        return true;
    }

    private Map<String, AppDefinition> loadAndValidate() {
        List<AppDefinition> loaded = appRepository.loadAll();
        if (loaded.size() > properties.getMaxApps()) {
            throw new IllegalStateException("应用数量超过上限: " + properties.getMaxApps());
        }
        Instant now = Instant.now();
        Map<String, AppDefinition> result = new LinkedHashMap<>(loaded.size() * 2);
        for (AppDefinition app : loaded) {
            validateApp(app, now);
            if (result.put(app.getAppId(), app) != null) {
                throw new IllegalStateException("appId 重复: " + app.getAppId());
            }
        }
        return Map.copyOf(result);
    }

    private void validateApp(AppDefinition app, Instant now) {
        String appId = app.getAppId();
        if (appId == null || !APP_ID_PATTERN.matcher(appId).matches()) {
            throw new IllegalStateException("appId 格式非法（需匹配 ^[a-z0-9][a-z0-9_-]{2,31}$）: " + appId);
        }
        if (app.getAllowedTypes() == null || app.getAllowedTypes().isEmpty()) {
            throw new IllegalStateException("allowedTypes 不能为空: " + appId);
        }
        for (String type : app.getAllowedTypes()) {
            if (!KNOWN_TYPES.contains(type)) {
                throw new IllegalStateException("allowedTypes 包含未知类型: " + type + " (appId=" + appId + ")");
            }
        }
        String defaultType = app.getDefaultType() == null ? null : app.getDefaultType().trim().toUpperCase(Locale.ROOT);
        if (defaultType == null || !app.getAllowedTypes().contains(defaultType)) {
            throw new IllegalStateException("defaultType 不在 allowedTypes 内: " + appId);
        }
        validateQuota("challengePerMinute", app.getQuotas().getChallengePerMinute(), appId);
        validateQuota("verifyPerMinute", app.getQuotas().getVerifyPerMinute(), appId);
        validateQuota("challengePerDay", app.getQuotas().getChallengePerDay(), appId);
        for (String cidr : app.getAllowedIps()) {
            try {
                ClientIpResolver.Cidr.parse(cidr);
            } catch (RuntimeException e) {
                throw new IllegalStateException("allowedIps 包含非法 CIDR: " + cidr + " (appId=" + appId + ")");
            }
        }
        if (app.getTicketTtlSeconds() < 30 || app.getTicketTtlSeconds() > 3600) {
            throw new IllegalStateException("ticketTtlSeconds 必须在 30~3600 之间: " + appId);
        }
        validateSecret(app.getAppSecret(), "appSecret", appId);
        if (app.getPreviousSecret() != null && !app.getPreviousSecret().isBlank()) {
            validateSecret(app.getPreviousSecret(), "previousSecret", appId);
            if (app.getPreviousSecretExpiresAt() == null) {
                throw new IllegalStateException("配置 previousSecret 时必须同时配置 previous_secret_expires_at: " + appId);
            }
            if (!app.getPreviousSecretExpiresAt().isAfter(now)) {
                log.warn("应用 {} 的 previousSecret 已过期，将被忽略", appId);
            }
        }
    }

    private void validateQuota(String name, int value, String appId) {
        if (value <= 0 || value > 10_000_000) {
            throw new IllegalStateException(name + " 必须在 1~10000000 之间: " + appId);
        }
    }

    private void validateSecret(String secret, String field, String appId) {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException(field + " 长度必须 >= 32 字符: " + appId);
        }
        if (secret.contains("${")) {
            throw new IllegalStateException(field + " 存在未解析的占位符: " + appId);
        }
    }
}
