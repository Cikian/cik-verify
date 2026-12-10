package cn.cikian.captcha.spring.autoconfiguration;

import cn.cikian.captcha.application.ImageCaptchaProperties;
import cn.cikian.captcha.resource.DefaultBuiltInResources;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

import java.util.List;

/**
 * <p>
 * 验证码 Spring Boot 配置属性
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Data
@EqualsAndHashCode(callSuper = true)
@ConfigurationProperties(prefix = "captcha")
public class SpringImageCaptchaProperties extends ImageCaptchaProperties {
    /** 是否初始化默认资源. */
    private Boolean initDefaultResource = false;
    /** 默认资源的位置. */
    private String defaultResourcePrefix = DefaultBuiltInResources.PATH_PREFIX;
    /** 字体包路径. */
    private List<String> fontPath;
    /** 二次验证配置. */
    @NestedConfigurationProperty
    private SecondaryVerificationProperties secondary;
}
