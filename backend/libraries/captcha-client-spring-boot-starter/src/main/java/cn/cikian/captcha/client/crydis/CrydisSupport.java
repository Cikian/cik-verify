package cn.cikian.captcha.client.crydis;

import cn.cikian.crydis.model.CrydisConfiguration;
import cn.cikian.crydis.service.Crydis;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;

import java.net.URI;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * <p>
 * Crydis 引导：验证码 Java SDK 内置 crydis，开箱即用访问 Redis
 * </p>
 *
 * <p>本类与 {@code captcha-springboot-starter} 中的
 * {@code cn.cikian.captcha.spring.crydis.CrydisSupport} 逻辑完全一致，仅包名不同：
 * SDK 不依赖 starter，因此各自保留一份，避免把整个 starter 拉进宿主项目。
 * 本副本只负责"引导"，不注册任何 Spring Bean，由
 * {@code CaptchaClientAutoConfiguration} 在需要 Redis 时显式调用。</p>
 *
 * <p>优先级约定（与 {@code docs/archive/早期用户接入指南.md} 保持一致）：</p>
 * <ol>
 *   <li>宿主项目已经自行初始化 crydis（{@code Crydis.getRedisClient() != null}，例如
 *       宿主配置了 {@code ck.crydis.enable=true}）→ 直接复用宿主提供的 crydis 与连接池；</li>
 *   <li>宿主配置了 {@code ck.crydis.*} → 使用宿主的 crydis 配置；</li>
 *   <li>宿主配置了 Spring Boot 标准 Redis 配置（{@code spring.data.redis.*}，兼容 Boot 2.4 之前的
 *       {@code spring.redis.*}）→ 用这些配置初始化内置 crydis，宿主无需再引入
 *       {@code spring-boot-starter-data-redis}；</li>
 *   <li>都没有 → 视为未使用 Redis，自动回落到本地缓存。</li>
 * </ol>
 *
 * <p>本类只负责"引导"，不缓存连接；连接池生命周期由 crydis 管理。
 * 仅当连接池由本类创建时，{@link #shutdownIfOwned()} 才会关闭它，避免误关宿主自己的连接池。</p>
 *
 * <p>注意：这里刻意只依赖 {@code spring-core} 的 {@link Environment}，不使用
 * {@code Binder} 等可能随 Spring Boot 版本迁移的 API，降低 SDK 与 Spring Boot 版本的耦合。</p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class CrydisSupport {

    /** crydis 原生配置前缀. */
    public static final String CRYDIS_PREFIX = "ck.crydis";
    /** Spring Boot 2.4+ / 3.x / 4.x 的 Redis 配置前缀. */
    public static final String SPRING_DATA_REDIS_PREFIX = "spring.data.redis";
    /** Spring Boot 2.4 之前的 Redis 配置前缀（兼容老项目）. */
    public static final String SPRING_REDIS_PREFIX = "spring.redis";
    /** 显式关闭"验证码使用 Redis"的开关（默认自动判断）. */
    public static final String REDIS_ENABLED_PROPERTY = "captcha.redis.enabled";

    private static final Logger log = LoggerFactory.getLogger(CrydisSupport.class);

    /** 由本类创建的 RedisClient 实例，用于关闭时判断归属（仅关闭自己创建的连接池）. */
    private static volatile Object ownedClient;

    private CrydisSupport() {
    }

    /**
     * 是否配置了 Redis（可被 {@code captcha.redis.enabled=false} 显式关闭）。
     *
     * <p>只读取配置、不建立连接，可安全用于 {@code Condition} 判断。</p>
     */
    public static boolean isRedisConfigured(Environment environment) {
        if (environment == null) {
            return false;
        }
        Boolean enabled = environment.getProperty(REDIS_ENABLED_PROPERTY, Boolean.class);
        if (Boolean.FALSE.equals(enabled)) {
            return false;
        }
        if (hasText(environment.getProperty(CRYDIS_PREFIX + ".host"))) {
            return true;
        }
        if (Boolean.TRUE.equals(environment.getProperty(CRYDIS_PREFIX + ".enable", Boolean.class))) {
            return true;
        }
        return hasSpringRedisConfig(environment, SPRING_DATA_REDIS_PREFIX)
                || hasSpringRedisConfig(environment, SPRING_REDIS_PREFIX);
    }

    /**
     * 确保 crydis 可用。
     *
     * @param environment Spring 环境
     * @return true 表示 Redis 可用（宿主已初始化 / 已由 crydis 自动装配接管 / 本次初始化成功）；
     * false 表示未配置 Redis
     */
    public static synchronized boolean ensureInitialized(Environment environment) {
        if (environment != null
                && Boolean.FALSE.equals(environment.getProperty(REDIS_ENABLED_PROPERTY, Boolean.class))) {
            // captcha.redis.enabled=false 是"验证码不使用 Redis"的硬开关，
            // 优先级高于"宿主已初始化 crydis"：宿主用 Redis 不代表验证码也要用。
            return false;
        }
        if (Crydis.getRedisClient() != null) {
            // 宿主已经自行初始化 crydis（ck.crydis.enable=true 或手动 Crydis.init），直接复用
            return true;
        }
        if (!isRedisConfigured(environment)) {
            return false;
        }
        if (Boolean.TRUE.equals(environment.getProperty(CRYDIS_PREFIX + ".enable", Boolean.class))) {
            // ck.crydis.enable=true 时由 crydis 自己的自动装配建池，这里不能再建一次，
            // 否则会替换并关闭对方刚创建的连接池（crydis 会打印"已被初始化过"的告警）。
            log.debug("检测到 ck.crydis.enable=true，Redis 连接池交由 CrydisAutoConfiguration 初始化");
            return true;
        }
        CrydisConfiguration configuration = resolveConfiguration(environment);
        if (configuration == null) {
            return false;
        }
        Crydis.init(configuration);
        ownedClient = Crydis.getRedisClient();
        log.info("验证码已使用内置 Crydis 初始化 Redis：host={}, port={}, database={}",
                configuration.getHost(), configuration.getPort(), configuration.getDatabase());
        return true;
    }

    /**
     * 关闭由本类创建、且当前仍是 crydis 静态入口的连接池。
     *
     * <p>幂等；宿主自己创建（{@code ck.crydis.enable=true} 或手动 init）的连接池不会被关闭。</p>
     */
    public static synchronized void shutdownIfOwned() {
        Object owned = ownedClient;
        ownedClient = null;
        if (owned == null) {
            return;
        }
        if (owned == Crydis.getRedisClient()) {
            try {
                Crydis.destroy();
                log.info("验证码内置 Crydis 连接池已随 Spring 容器关闭");
            } catch (RuntimeException e) {
                log.warn("关闭内置 Crydis 连接池失败", e);
            }
        }
    }

    /**
     * 把毫秒级过期时间换算成 Redis 支持的秒（Redis 过期精度为秒，不足 1 秒按 1 秒处理）。
     */
    public static long toRedisSeconds(long expire, TimeUnit timeUnit) {
        if (timeUnit == null) {
            throw new IllegalArgumentException("timeUnit 不能为 null");
        }
        long seconds = timeUnit.toSeconds(expire);
        return seconds < 1L ? 1L : seconds;
    }

    /**
     * 按配置来源构建 crydis 配置，未配置 Redis 时返回 null。
     */
    private static CrydisConfiguration resolveConfiguration(Environment environment) {
        if (hasText(environment.getProperty(CRYDIS_PREFIX + ".host"))) {
            return fromCrydisProperties(environment);
        }
        CrydisConfiguration configuration = fromSpringRedis(environment, SPRING_DATA_REDIS_PREFIX);
        if (configuration != null) {
            return configuration;
        }
        return fromSpringRedis(environment, SPRING_REDIS_PREFIX);
    }

    private static CrydisConfiguration fromCrydisProperties(Environment environment) {
        CrydisConfiguration configuration = new CrydisConfiguration();
        configuration.setHost(environment.getProperty(CRYDIS_PREFIX + ".host").trim());
        configuration.setPort(intValue(environment, CRYDIS_PREFIX + ".port", 6379));
        configuration.setUser(trimToNull(environment.getProperty(CRYDIS_PREFIX + ".user")));
        configuration.setPassword(trimToNull(environment.getProperty(CRYDIS_PREFIX + ".password")));
        configuration.setDatabase(intValue(environment, CRYDIS_PREFIX + ".database", 0));
        configuration.setTimeout(intValue(environment, CRYDIS_PREFIX + ".timeout", 3000));
        configuration.setMaxActive(intValue(environment, CRYDIS_PREFIX + ".max-active", 50));
        configuration.setMaxIdle(intValue(environment, CRYDIS_PREFIX + ".max-idle", 10));
        configuration.setMinIdle(intValue(environment, CRYDIS_PREFIX + ".min-idle", 5));
        configuration.setMaxWait(longValue(environment, CRYDIS_PREFIX + ".max-wait", 3000L));
        List<String> allowedPackages = stringList(environment, CRYDIS_PREFIX + ".allowed-packages");
        if (allowedPackages != null) {
            configuration.setAllowedPackages(allowedPackages);
        }
        Boolean unwrap = environment.getProperty(CRYDIS_PREFIX + ".unwrap-quoted-string", Boolean.class);
        if (unwrap != null) {
            configuration.setUnwrapQuotedString(unwrap);
        }
        return configuration;
    }

    /**
     * 从 Spring Boot 标准 Redis 配置构建 crydis 配置（crydis 只支持单机模式）。
     */
    private static CrydisConfiguration fromSpringRedis(Environment environment, String prefix) {
        String url = trimToNull(environment.getProperty(prefix + ".url"));
        String host = trimToNull(environment.getProperty(prefix + ".host"));
        if (url == null && host == null) {
            return null;
        }
        CrydisConfiguration configuration = new CrydisConfiguration();
        if (url != null) {
            // 与 Spring Boot 一致：url 优先，解析成功时忽略 host/port
            applyRedisUrl(configuration, url);
        }
        if (!hasText(configuration.getHost()) && host != null) {
            configuration.setHost(host);
        }
        if (!hasText(configuration.getHost())) {
            return null;
        }
        Integer port = intValueOrNull(environment, prefix + ".port");
        if (port != null && url == null) {
            configuration.setPort(port);
        }
        String username = trimToNull(environment.getProperty(prefix + ".username"));
        if (username != null && configuration.getUser() == null) {
            configuration.setUser(username);
        }
        String password = environment.getProperty(prefix + ".password");
        if (hasText(password) && configuration.getPassword() == null) {
            configuration.setPassword(password);
        }
        Integer database = intValueOrNull(environment, prefix + ".database");
        if (database != null && url == null) {
            configuration.setDatabase(database);
        }
        Long timeoutMillis = durationMillis(environment.getProperty(prefix + ".timeout"));
        if (timeoutMillis != null && timeoutMillis > 0) {
            configuration.setTimeout(timeoutMillis.intValue());
        }
        applyPoolSize(environment, prefix, configuration);
        return configuration;
    }

    /**
     * 解析 {@code redis://[user:password@]host:port[/database]} 形式的地址。
     */
    private static void applyRedisUrl(CrydisConfiguration configuration, String url) {
        try {
            URI uri = URI.create(url.trim());
            String scheme = uri.getScheme();
            if (!"redis".equalsIgnoreCase(scheme) && !"rediss".equalsIgnoreCase(scheme)) {
                log.warn("不支持的 Redis URL 协议：{}，已忽略该 url 配置", scheme);
                return;
            }
            if ("rediss".equalsIgnoreCase(scheme)) {
                log.warn("crydis 暂不支持 TLS（rediss），将按明文 redis 连接：{}", uri.getHost());
            }
            if (hasText(uri.getHost())) {
                configuration.setHost(uri.getHost());
            }
            if (uri.getPort() > 0) {
                configuration.setPort(uri.getPort());
            }
            String userInfo = uri.getUserInfo();
            if (hasText(userInfo)) {
                int split = userInfo.indexOf(':');
                if (split >= 0) {
                    configuration.setUser(decode(userInfo.substring(0, split)));
                    configuration.setPassword(decode(userInfo.substring(split + 1)));
                } else {
                    configuration.setPassword(decode(userInfo));
                }
            }
            String path = uri.getPath();
            if (hasText(path) && !"/".equals(path)) {
                try {
                    configuration.setDatabase(Integer.parseInt(path.substring(1)));
                } catch (NumberFormatException e) {
                    log.warn("无法解析 Redis URL 中的 database：{}", path);
                }
            }
        } catch (IllegalArgumentException e) {
            log.warn("无法解析 Redis URL：{}", url, e);
        }
    }

    private static void applyPoolSize(Environment environment, String prefix,
                                      CrydisConfiguration configuration) {
        String[] poolPrefixes = {prefix + ".lettuce.pool.", prefix + ".jedis.pool."};
        for (String poolPrefix : poolPrefixes) {
            Integer maxActive = intValueOrNull(environment, poolPrefix + "max-active");
            Integer maxIdle = intValueOrNull(environment, poolPrefix + "max-idle");
            Integer minIdle = intValueOrNull(environment, poolPrefix + "min-idle");
            Long maxWait = durationMillis(environment.getProperty(poolPrefix + "max-wait"));
            if (maxActive != null) {
                configuration.setMaxActive(maxActive);
            }
            if (maxIdle != null) {
                configuration.setMaxIdle(maxIdle);
            }
            if (minIdle != null) {
                configuration.setMinIdle(minIdle);
            }
            if (maxWait != null && maxWait > 0) {
                configuration.setMaxWait(maxWait);
            }
        }
    }

    private static boolean hasSpringRedisConfig(Environment environment, String prefix) {
        return hasText(environment.getProperty(prefix + ".url"))
                || hasText(environment.getProperty(prefix + ".host"));
    }

    private static String decode(String value) {
        try {
            return URLDecoder.decode(value, "UTF-8");
        } catch (Exception e) {
            return value;
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private static Integer intValue(Environment environment, String key, int defaultValue) {
        Integer value = intValueOrNull(environment, key);
        return value != null ? value : defaultValue;
    }

    private static Integer intValueOrNull(Environment environment, String key) {
        String value = trimToNull(environment.getProperty(key));
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException e) {
            log.warn("配置 {}={} 不是合法的整数，已忽略", key, value);
            return null;
        }
    }

    private static long longValue(Environment environment, String key, long defaultValue) {
        Long value = durationMillis(environment.getProperty(key));
        return value != null ? value : defaultValue;
    }

    /**
     * 解析 Spring Boot 的时长写法：{@code 3000}、{@code 3000ms}、{@code 2s}、{@code 1m}、
     * {@code PT3S}（ISO-8601），统一返回毫秒。
     */
    private static Long durationMillis(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        try {
            if (value.startsWith("P") || value.startsWith("p")) {
                return java.time.Duration.parse(value.toUpperCase()).toMillis();
            }
            String lower = value.toLowerCase();
            if (lower.endsWith("ms")) {
                return Long.parseLong(lower.substring(0, lower.length() - 2).trim());
            }
            if (lower.endsWith("s")) {
                return (long) (Double.parseDouble(lower.substring(0, lower.length() - 1).trim()) * 1000);
            }
            if (lower.endsWith("m")) {
                return (long) (Double.parseDouble(lower.substring(0, lower.length() - 1).trim()) * 60_000);
            }
            if (lower.endsWith("h")) {
                return (long) (Double.parseDouble(lower.substring(0, lower.length() - 1).trim()) * 3_600_000);
            }
            if (lower.endsWith("d")) {
                return (long) (Double.parseDouble(lower.substring(0, lower.length() - 1).trim()) * 86_400_000);
            }
            return Long.parseLong(lower);
        } catch (RuntimeException e) {
            log.warn("无法解析时长配置：{}，已使用默认值", raw);
            return null;
        }
    }

    /**
     * 读取列表配置：兼容 {@code key[0]=a&key[1]=b}（YAML 列表）与 {@code key=a,b}（逗号分隔）。
     */
    private static List<String> stringList(Environment environment, String key) {
        List<String> result = new ArrayList<>();
        for (int index = 0; ; index++) {
            String indexed = environment.getProperty(key + "[" + index + "]");
            if (indexed == null) {
                break;
            }
            if (hasText(indexed)) {
                result.add(indexed.trim());
            }
        }
        if (!result.isEmpty()) {
            return result;
        }
        String plain = trimToNull(environment.getProperty(key));
        if (plain == null) {
            return null;
        }
        for (String item : plain.split(",")) {
            if (hasText(item)) {
                result.add(item.trim());
            }
        }
        return result;
    }
}
