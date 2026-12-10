package cn.cikian.captcha.server.config;

import org.apache.catalina.connector.Connector;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * <p>
 * 管理面独立端口：为 Tomcat 增加一个绑定到内网地址的 connector
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "captcha-server.admin", name = "enabled", havingValue = "true")
public class AdminConnectorConfiguration {

    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> adminConnectorCustomizer(
            CaptchaServerProperties properties) {
        return factory -> {
            CaptchaServerProperties.Admin admin = properties.getAdmin();
            Connector connector = new Connector();
            connector.setPort(admin.getPort());
            if (admin.getBindAddress() != null && !admin.getBindAddress().isBlank()) {
                connector.setProperty("address", admin.getBindAddress().trim());
            }
            connector.setProperty("connectionTimeout", "5000");
            factory.addAdditionalConnectors(connector);
        };
    }
}
