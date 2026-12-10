package cn.cikian.captcha.server.service;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.config.AppDefinition;
import cn.cikian.crydis.service.Crydis;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * <p>
 * 基于 Redis 原子自增的配额实现：兼容 Redis 3.0（INCR + EXPIRE，不使用 Redis 6 命令）
 * </p>
 *
 * <p>原实现用 Lua 脚本把"分钟计数 + 日计数 + 超限判断"放在一次原子调用中；crydis 不提供
 * {@code EVAL}，这里改为逐条命令：先 {@code INCR} 分钟键（返回 1 时 {@code EXPIRE}），
 * 再 {@code INCR} 对应的日键（返回 1 时 {@code EXPIRE}），最后用返回值判断是否超限。
 * {@code INCR} 本身是原子的，超限也照样计数，与 Lua 语义一致；{@code INCR} 与
 * {@code EXPIRE} 之间非原子，但 key 名带"分钟/日期"维度，即使 EXPIRE 丢失也只会留下一个
 * 永不过期、以后再也不会被读取的历史 key，不影响配额正确性。</p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote 去掉 Lua 后不再有跨 key 的原子性，但配额只需要单 key 计数原子，语义不变
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class RedisQuotaStore implements QuotaStore {

    private static final String MINUTE_KEY_PREFIX = "captcha:rl:app:";
    private static final String CHALLENGE_DAY_KEY_PREFIX = "captcha:quota:app:";
    private static final String VERIFY_DAY_KEY_PREFIX = "captcha:quota:app:";
    private static final DateTimeFormatter MINUTE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private static final long MINUTE_TTL_SECONDS = 120L;

    private final Clock clock;

    public RedisQuotaStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public QuotaResult acquire(String appId, Scope scope, AppDefinition.QuotaLimits limits) {
        LocalDateTime now = LocalDateTime.now(clock);
        String minuteKey = MINUTE_KEY_PREFIX + appId + ":" + scope.name().toLowerCase(Locale.ROOT)
                + ":" + MINUTE_FORMAT.format(now);
        String challengeDayKey = CHALLENGE_DAY_KEY_PREFIX + appId + ":" + DAY_FORMAT.format(now);
        String verifyDayKey = VERIFY_DAY_KEY_PREFIX + appId + ":verify:" + DAY_FORMAT.format(now);

        int minuteLimit = scope == Scope.CHALLENGE
                ? limits.getChallengePerMinute() : limits.getVerifyPerMinute();
        int dayLimit = scope == Scope.CHALLENGE ? limits.getChallengePerDay() : Integer.MAX_VALUE;
        long dayTtl = Math.max(60L, Duration.between(now,
                now.toLocalDate().plusDays(1).atStartOfDay()).getSeconds());

        try {
            long minuteCount = incrementAndExpireOnFirst(minuteKey, MINUTE_TTL_SECONDS);
            long dayCount;
            if (scope == Scope.CHALLENGE) {
                dayCount = incrementAndExpireOnFirst(challengeDayKey, dayTtl);
            } else {
                dayCount = incrementAndExpireOnFirst(verifyDayKey, dayTtl);
            }
            boolean minuteExceeded = minuteCount > minuteLimit;
            boolean dailyExceeded = !minuteExceeded && scope == Scope.CHALLENGE && dayCount > dayLimit;
            boolean allowed = !minuteExceeded
                    && !(scope == Scope.CHALLENGE && dayCount > dayLimit);
            return new QuotaResult(allowed, dailyExceeded, minuteCount, dayCount);
        } catch (ApiException e) {
            throw e;
        } catch (RuntimeException e) {
            throw ApiException.internal("配额服务不可用");
        }
    }

    /**
     * 自增计数；首次创建（返回 1）时设置过期时间，避免计数器永久驻留。
     */
    private long incrementAndExpireOnFirst(String key, long ttlSeconds) {
        Long value = Crydis.incrBy(key, 1L);
        if (value == null) {
            throw ApiException.internal("配额服务返回异常");
        }
        if (value == 1L) {
            Crydis.expire(key, Math.max(1L, ttlSeconds), TimeUnit.SECONDS);
        }
        return value;
    }
}
