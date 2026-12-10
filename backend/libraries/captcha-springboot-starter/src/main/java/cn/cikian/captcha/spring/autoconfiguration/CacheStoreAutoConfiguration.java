package cn.cikian.captcha.spring.autoconfiguration;

import cn.cikian.captcha.cache.CacheStore;
import cn.cikian.captcha.cache.impl.LocalCacheStore;
import cn.cikian.captcha.resource.ResourceStore;
import cn.cikian.captcha.resource.impl.LocalMemoryResourceStore;
import cn.cikian.captcha.spring.crydis.CrydisBootstrap;
import cn.cikian.captcha.spring.crydis.CrydisRedisAutoConfiguration;
import cn.cikian.captcha.spring.plugins.RedisResourceStore;
import cn.cikian.captcha.spring.store.impl.RedisCacheStore;
import cn.cikian.crydis.service.Crydis;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/**
 * <p>
 * 缓存存储器自动配置类
 * </p>
 *
 * <p>是否使用 Redis 由 {@link CrydisBootstrap} 是否存在决定：只要宿主配置了
 * {@code ck.crydis.*} 或 Spring Boot 标准的 {@code spring.data.redis.*}（兼容 {@code spring.redis.*}），
 * starter 就会用内置 crydis 初始化连接并使用 Redis 实现；否则回落到本地缓存。</p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@AutoConfigureAfter(CrydisRedisAutoConfiguration.class)
@Configuration(proxyBeanMethods = false)
public class CacheStoreAutoConfiguration {

    /**
     * <p>
     * Redis 缓存存储器配置
     * </p>
     *
     * @author Cikian
     * @version 1.0
     * @implNote
     * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
     * @since 2026/7/20
     */
    @Order(1)
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(Crydis.class)
    public static class RedisCacheStoreConfiguration {

        @Bean(destroyMethod = "close")
        @ConditionalOnBean(CrydisBootstrap.class)
        @ConditionalOnMissingBean(CacheStore.class)
        public CacheStore redis() {
            return new RedisCacheStore();
        }


        @Bean
        @ConditionalOnBean(CrydisBootstrap.class)
        @ConditionalOnMissingBean(ResourceStore.class)
        public ResourceStore redisResourceStore() {
            return new RedisResourceStore();
        }
    }

    /**
     * <p>
     * 本地缓存存储器配置
     * </p>
     *
     * @author Cikian
     * @version 1.0
     * @implNote
     * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
     * @since 2026/7/20
     */
    @Order(2)
    @Configuration(proxyBeanMethods = false)
    public static class LocalCacheStoreConfiguration {

        @Bean(destroyMethod = "close")
        @ConditionalOnMissingBean(CacheStore.class)
        public CacheStore local() {
            return new LocalCacheStore();
        }

        @Bean
        @ConditionalOnMissingBean(ResourceStore.class)
        public ResourceStore resourceStore() {
            return new LocalMemoryResourceStore();
        }

    }

}
