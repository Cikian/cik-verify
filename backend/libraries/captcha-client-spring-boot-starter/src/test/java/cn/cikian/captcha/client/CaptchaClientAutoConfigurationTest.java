package cn.cikian.captcha.client;

import cn.cikian.captcha.client.ticket.CaptchaTicketService;
import cn.cikian.captcha.client.ticket.MemoryTicketStore;
import cn.cikian.captcha.client.ticket.RedisTicketStore;
import cn.cikian.captcha.client.ticket.TicketStore;
import cn.cikian.captcha.client.web.CaptchaClientController;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * <p>
 * SDK 自动装配测试：Web/非 Web 环境、ticket 存储选择、配置失败 fail-fast
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
class CaptchaClientAutoConfigurationTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CaptchaClientAutoConfiguration.class));

    @Test
    void shouldCreateBeansWithMemoryStore() {
        runner.withPropertyValues(baseProperties())
                .run(context -> {
                    assertThat(context).hasSingleBean(CaptchaClient.class);
                    assertThat(context).hasSingleBean(TicketStore.class);
                    assertThat(context).hasSingleBean(CaptchaTicketService.class);
                    assertThat(context.getBean(TicketStore.class)).isInstanceOf(MemoryTicketStore.class);
                });
    }

    /**
     * ticket-store=redis 且没有配置任何 Redis（ck.crydis.* / spring.data.redis.* / spring.redis.*）
     * 时必须启动失败（fail-fast），语义与原"缺少 Redis 客户端"时一致。
     */
    @Test
    void redisStoreWithoutRedisConfigShouldFailFast() {
        runner.withPropertyValues(concat(baseProperties(), "ck.captcha.ticket-store=redis"))
                .run(context -> assertThat(context).hasFailed());
    }

    /**
     * ck.crydis.enable=true 表示宿主已把连接池交给 crydis 自动装配，SDK 只做复用，
     * 因此无需本机 Redis 即可完成装配。
     */
    @Test
    void redisStoreWithCrydisEnabledShouldUseRedisTicketStore() {
        runner.withPropertyValues(concat(baseProperties(), "ck.captcha.ticket-store=redis",
                        "ck.crydis.enable=true"))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(TicketStore.class)).isInstanceOf(RedisTicketStore.class);
                });
    }

    @Test
    void weakSecretShouldFailFast() {
        runner.withPropertyValues(concat(baseProperties(), "ck.captcha.app-secret=short"))
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void insecureHttpShouldFailByDefault() {
        runner.withPropertyValues("ck.captcha.service-url=http://captcha.example.com",
                        "ck.captcha.app-id=demo-app",
                        "ck.captcha.app-secret=" + SECRET,
                        "ck.captcha.ticket-store=memory")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void disabledShouldCreateNoBeans() {
        runner.withPropertyValues(concat(baseProperties(), "ck.captcha.enabled=false"))
                .run(context -> {
                    assertThat(context).doesNotHaveBean(CaptchaClient.class);
                    assertThat(context).doesNotHaveBean(CaptchaTicketService.class);
                });
    }

    @Test
    void webContextShouldRegisterController() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(CaptchaClientAutoConfiguration.class,
                        CaptchaClientWebAutoConfiguration.class))
                .withPropertyValues(baseProperties())
                .run(context -> assertThat(context).hasSingleBean(CaptchaClientController.class));
    }

    private String[] baseProperties() {
        return new String[]{
                "ck.captcha.service-url=https://captcha.example.com",
                "ck.captcha.app-id=demo-app",
                "ck.captcha.app-secret=" + SECRET,
                "ck.captcha.ticket-store=memory"
        };
    }

    private String[] concat(String[] source, String... extra) {
        String[] result = new String[source.length + extra.length];
        System.arraycopy(source, 0, result, 0, source.length);
        System.arraycopy(extra, 0, result, source.length, extra.length);
        return result;
    }
}
