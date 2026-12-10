package cn.cikian.captcha.spring.crydis;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;

/**
 * <p>
 * Crydis 生命周期引导 Bean：容器启动时确保 crydis 可用，容器关闭时只释放自己创建的连接池
 * </p>
 *
 * <p>该 Bean 只在检测到 Redis 配置时才会被注册（见 {@link CrydisConfiguredCondition}），
 * 因此可以用 {@code @ConditionalOnBean(CrydisBootstrap.class)} 判断"验证码是否需要 Redis"。</p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public class CrydisBootstrap implements InitializingBean, DisposableBean {

    private final Environment environment;

    private volatile boolean redisAvailable;

    public CrydisBootstrap(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        this.redisAvailable = CrydisSupport.ensureInitialized(environment);
    }

    @Override
    public void destroy() {
        CrydisSupport.shutdownIfOwned();
    }

    /**
     * Redis 是否可用（初始化结果）。
     */
    public boolean isRedisAvailable() {
        return redisAvailable;
    }
}
