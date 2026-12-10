package cn.cikian.captcha.cache;

import cn.cikian.captcha.common.AnyMap;

import java.util.concurrent.TimeUnit;

/**
 * <p>
 * 验证码缓存存储接口
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public interface CacheStore extends AutoCloseable {

    /**
     * 读取缓存数据通过key
     *
     * @param key key
     * @return AnyMap
     */
    AnyMap getCache(String key);

    /**
     * 获取并删除数据 通过key
     *
     * @param key key
     * @return AnyMap
     */
    AnyMap getAndRemoveCache(String key);

    /**
     * 添加缓存数据
     *
     * @param key      key
     * @param data     data
     * @param expire   过期时间
     * @param timeUnit 过期时间单位
     * @return boolean
     */
    boolean setCache(String key, AnyMap data, Long expire, TimeUnit timeUnit);


    /**
     * incr 数字
     *
     * @param key      key
     * @param delta    境量
     * @param expire   过期时间
     * @param timeUnit 过期时间单位
     * @return Long
     */
    Long incr(String key, long delta, Long expire, TimeUnit timeUnit);

    /**
     * get 数字
     *
     * @param key key
     * @return Long
     */
    Long getLong(String key);
}
