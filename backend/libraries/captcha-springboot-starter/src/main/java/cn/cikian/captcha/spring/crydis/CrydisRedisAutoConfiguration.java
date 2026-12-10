package cn.cikian.captcha.spring.crydis;

import cn.cikian.crydis.service.Crydis;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * <p>
 * 内置 Crydis 自动装配：宿主未提供 crydis 时，starter 用自己的 crydis 访问 Redis
 * </p>
 *
 * <p>宿主已经使用 crydis（{@code ck.crydis.enable=true} 或手动初始化）时，本装配只做复用，
 * 不会重复创建连接池，也不会在容器关闭时关闭宿主的连接池。</p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(Crydis.class)
@AutoConfigureAfter(name = "cn.cikian.crydis.autoconfigure.CrydisAutoConfiguration")
public class CrydisRedisAutoConfiguration {

    /**
     * 只在配置了 Redis 时注册；缓存/资源存储据此判断是否使用 Redis 实现。
     */
    @Bean
    @Conditional(CrydisConfiguredCondition.class)
    @ConditionalOnMissingBean(CrydisBootstrap.class)
    public CrydisBootstrap crydisBootstrap(Environment environment) {
        return new CrydisBootstrap(environment);
    }
}
