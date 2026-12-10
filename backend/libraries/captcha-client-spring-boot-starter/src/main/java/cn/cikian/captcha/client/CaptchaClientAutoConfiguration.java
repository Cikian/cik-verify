package cn.cikian.captcha.client;

import cn.cikian.captcha.client.crydis.CrydisSupport;
import cn.cikian.captcha.client.ticket.CaptchaTicketService;
import cn.cikian.captcha.client.ticket.MemoryTicketStore;
import cn.cikian.captcha.client.ticket.RedisTicketStore;
import cn.cikian.captcha.client.ticket.TicketStore;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * <p>
 * Java SDK 自动装配：签名客户端、ticket 存储与 ticket 服务
 * </p>
 *
 * <p>Redis 由内置 crydis 访问（传递依赖），宿主无需引入 spring-boot-starter-data-redis。
 * 宿主自己配置了 crydis（{@code ck.crydis.enable=true} 或手动初始化）时直接复用宿主的连接池，
 * 不会被重复创建，也不会在容器关闭时被关闭。</p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@AutoConfiguration(afterName = "cn.cikian.crydis.autoconfigure.CrydisAutoConfiguration")
@ConditionalOnProperty(prefix = "ck.captcha", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(CaptchaClientProperties.class)
public class CaptchaClientAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public CaptchaClient captchaClient(CaptchaClientProperties properties) {
        return new CaptchaClient(properties);
    }

    /**
     * ticket 存储：{@code ticket-store=redis} 时先确保 crydis 可用，未配置任何 Redis 则 fail-fast；
     * {@code ticket-store=memory} 时不触碰任何 Redis 相关类型。
     */
    @Bean
    @ConditionalOnMissingBean
    public TicketStore captchaTicketStore(CaptchaClientProperties properties, Environment environment) {
        properties.validate();
        if ("redis".equalsIgnoreCase(properties.getTicketStore())) {
            if (!CrydisSupport.ensureInitialized(environment)) {
                throw new IllegalStateException(
                        "ck.captcha.ticket-store=redis 但未配置 Redis：请设置 ck.crydis.host"
                                + "（或 ck.crydis.enable=true），或配置 spring.data.redis.host");
            }
            return new RedisTicketStore();
        }
        return new MemoryTicketStore();
    }

    /**
     * 容器关闭时只释放由 SDK 自己创建的 crydis 连接池；宿主自建的连接池不受影响。
     * 未使用 Redis 时该钩子为空操作。
     */
    @Bean
    public DisposableBean crydisShutdownHook() {
        return CrydisSupport::shutdownIfOwned;
    }

    @Bean
    @ConditionalOnMissingBean
    public CaptchaTicketService captchaTicketService(CaptchaClientProperties properties,
                                                     TicketStore ticketStore) {
        return new CaptchaTicketService(properties, ticketStore);
    }
}
