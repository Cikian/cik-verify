package cn.cikian.captcha.spring.store.impl;

import cn.cikian.captcha.cache.CacheStore;
import cn.cikian.captcha.common.AnyMap;
import cn.cikian.captcha.spring.crydis.CrydisSupport;
import cn.cikian.crydis.service.Crydis;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.concurrent.TimeUnit;

/**
 * <p>
 * 基于 Redis 的缓存存储器（crydis 实现，无需宿主引入 spring-data-redis）
 * </p>
 *
 * <p>说明：</p>
 * <ul>
 *   <li>crydis 的过期精度为秒且要求不小于 1 秒，毫秒级配置统一用
 *       {@link CrydisSupport#toRedisSeconds(long, TimeUnit)} 兜底；</li>
 *   <li>{@link #getAndRemoveCache(String)} 原实现依赖 Lua 脚本做 GET+DEL 原子消费，
 *       crydis 不提供脚本能力，这里改用 {@code GETSET} 占位 + {@code DEL}：
 *       GETSET 是原子的，并发下只有一个调用方能拿到原值，其余调用方拿到占位符并按未命中处理，
 *       与"一次性消费"的语义等价。</li>
 * </ul>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class RedisCacheStore implements CacheStore {

    /**
     * 一次性消费的占位符：GETSET 认领成功后写入，随后立即 DEL。
     * 取值不是合法 JSON，即使 DEL 失败也不会被误解析成业务数据。
     */
    private static final String CLAIM_MARKER = "__cik_captcha_claimed__";

    private static final Type ANY_MAP_TYPE = new TypeToken<AnyMap>() {
    }.getType();

    private final Gson gson = new Gson();

    public RedisCacheStore() {
    }

    @Override
    public AnyMap getCache(String key) {
        return parse(Crydis.get(key));
    }

    @Override
    public AnyMap getAndRemoveCache(String key) {
        String json = Crydis.getSet(key, CLAIM_MARKER);
        Crydis.delete(key);
        return parse(json);
    }

    @Override
    public boolean setCache(String key, AnyMap data, Long expire, TimeUnit timeUnit) {
        String json = gson.toJson(data);
        if (expire == null) {
            Crydis.set(key, json);
        } else {
            Crydis.set(key, json, CrydisSupport.toRedisSeconds(expire, timeUnit), TimeUnit.SECONDS);
        }
        return true;
    }

    @Override
    public Long incr(String key, long delta, Long expire, TimeUnit timeUnit) {
        Long value = Crydis.incrBy(key, delta);
        if (expire != null) {
            Crydis.expire(key, CrydisSupport.toRedisSeconds(expire, timeUnit), TimeUnit.SECONDS);
        }
        return value;
    }

    @Override
    public Long getLong(String key) {
        String value = Crydis.get(key);
        if (value == null || value.isEmpty()) {
            return null;
        }
        return Long.valueOf(value);
    }

    @Override
    public void close() throws Exception {
        // 连接池由 crydis 统一管理，这里无需释放
    }

    private AnyMap parse(String json) {
        if (json == null || json.isEmpty() || CLAIM_MARKER.equals(json)) {
            return null;
        }
        return gson.fromJson(json, ANY_MAP_TYPE);
    }
}
