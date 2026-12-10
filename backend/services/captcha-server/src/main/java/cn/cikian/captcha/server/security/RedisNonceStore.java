package cn.cikian.captcha.server.security;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.spring.crydis.CrydisSupport;
import cn.cikian.crydis.service.Crydis;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * <p>
 * 基于 Redis 原子自增的 nonce 防重放实现（兼容 Redis 3.0）
 * </p>
 *
 * <p>用 {@code INCR} 的返回值判断是否首次使用：返回 1 表示本次请求原子地抢占了该 nonce，
 * 其余并发请求会拿到大于 1 的值而被拒绝，效果等价于原 {@code SET NX EX}。
 * 首次占用时再设置过期时间；{@code INCR} 与 {@code EXPIRE} 之间非原子，
 * 极端情况下（EXPIRE 丢失）只会留下一个不再被读取的 nonce key，不影响防重放正确性。</p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class RedisNonceStore implements NonceStore {

    private static final String KEY_PREFIX = "captcha:nonce:";

    @Override
    public boolean acquire(String appId, String nonce, Duration ttl) {
        String key = KEY_PREFIX + appId + ":" + nonce;
        try {
            Long count = Crydis.incrBy(key, 1L);
            if (count == null || count != 1L) {
                return false;
            }
            Crydis.expire(key, CrydisSupport.toRedisSeconds(ttl.toMillis(), TimeUnit.MILLISECONDS),
                    TimeUnit.SECONDS);
            return true;
        } catch (RuntimeException e) {
            throw ApiException.internal("防重放服务不可用");
        }
    }
}
