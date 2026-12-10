package cn.cikian.captcha.client;

import cn.cikian.captcha.client.ticket.CaptchaTicketService;
import cn.cikian.captcha.client.web.CaptchaClientController;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;

/**
 * <p>
 * Java SDK Web 自动装配：仅在 Servlet Web 应用中注册两个下游代理接口
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@AutoConfiguration(after = CaptchaClientAutoConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(name = "org.springframework.web.servlet.DispatcherServlet")
@ConditionalOnBean(CaptchaClient.class)
@ConditionalOnProperty(prefix = "ck.captcha", name = "enabled", havingValue = "true", matchIfMissing = true)
public class CaptchaClientWebAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public CaptchaClientController captchaClientController(CaptchaClient captchaClient,
                                                           CaptchaTicketService ticketService) {
        return new CaptchaClientController(captchaClient, ticketService);
    }
}
