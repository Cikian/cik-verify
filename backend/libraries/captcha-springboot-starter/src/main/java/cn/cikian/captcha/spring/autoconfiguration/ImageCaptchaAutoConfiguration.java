package cn.cikian.captcha.spring.autoconfiguration;


import cn.cikian.captcha.application.ImageCaptchaApplication;
import cn.cikian.captcha.application.TACBuilder;
import cn.cikian.captcha.cache.CacheStore;
import cn.cikian.captcha.generator.ImageCaptchaGenerator;
import cn.cikian.captcha.generator.ImageTransform;
import cn.cikian.captcha.generator.impl.transform.Base64ImageTransform;
import cn.cikian.captcha.interceptor.CaptchaInterceptor;
import cn.cikian.captcha.interceptor.EmptyCaptchaInterceptor;
import cn.cikian.captcha.resource.ImageCaptchaResourceManager;
import cn.cikian.captcha.resource.ResourceProviders;
import cn.cikian.captcha.resource.ResourceStore;
import cn.cikian.captcha.resource.impl.DefaultImageCaptchaResourceManager;
import cn.cikian.captcha.spring.common.util.URL;
import cn.cikian.captcha.spring.plugins.SpringMultiImageCaptchaGenerator;
import cn.cikian.captcha.spring.plugins.secondary.SecondaryVerificationApplication;
import cn.cikian.captcha.validator.ImageCaptchaValidator;
import cn.cikian.captcha.validator.impl.SimpleImageCaptchaValidator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.util.CollectionUtils;

/**
 * <p>
 * 验证码自动装配
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Slf4j
@Order
@Configuration
@AutoConfigureAfter(CacheStoreAutoConfiguration.class)
@EnableConfigurationProperties({SpringImageCaptchaProperties.class})
public class ImageCaptchaAutoConfiguration {


    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(ResourceStore.class)
    public ImageCaptchaResourceManager imageCaptchaResourceManager(ResourceStore resourceStore) {
        ResourceProviders resourceProviders = new ResourceProviders();
        return new DefaultImageCaptchaResourceManager(resourceStore, resourceProviders);
    }

    @Bean
    @ConditionalOnMissingBean
    public ImageTransform imageTransform() {
        return new Base64ImageTransform();
    }


    @Bean
    @ConditionalOnMissingBean
    public ImageCaptchaGenerator imageCaptchaTemplate(SpringImageCaptchaProperties prop,
                                                      ImageCaptchaResourceManager captchaResourceManager,
                                                      ImageTransform imageTransform,
                                                      BeanFactory beanFactory) {
        // 构建多验证码生成器
        ImageCaptchaGenerator captchaGenerator = new SpringMultiImageCaptchaGenerator(captchaResourceManager, imageTransform, beanFactory);
        return captchaGenerator;
    }

    @Bean
    @ConditionalOnMissingBean
    public ImageCaptchaValidator imageCaptchaValidator() {
        return new SimpleImageCaptchaValidator();
    }

    @Bean
    @ConditionalOnMissingBean
    public CaptchaInterceptor captchaInterceptor() {
        return new EmptyCaptchaInterceptor();
    }

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    @ConditionalOnBean(CacheStore.class)
    public ImageCaptchaApplication imageCaptchaApplication(ImageCaptchaGenerator captchaGenerator,
                                                           ImageCaptchaValidator imageCaptchaValidator,
                                                           CacheStore cacheStore,
                                                           ResourceStore resourceStore,
                                                           SpringImageCaptchaProperties prop,
                                                           CaptchaInterceptor captchaInterceptor,
                                                           ApplicationContext applicationContext
    ) {
        TACBuilder tacBuilder = TACBuilder.builder()
                .setResourceStore(resourceStore)
                .setGenerator(captchaGenerator)
                .setValidator(imageCaptchaValidator)
                .setCacheStore(cacheStore)
                .setProp(prop)
                .setInterceptor(captchaInterceptor);

        if (prop.getInitDefaultResource()) {
            tacBuilder.addDefaultTemplate(prop.getDefaultResourcePrefix());
        }
        if (!CollectionUtils.isEmpty(prop.getFontPath())) {
            // 读取字体包
            for (String fontPath : prop.getFontPath()) {
                int index = fontPath.indexOf(":");
                String[] split = index > 0 ? new String[]{fontPath.substring(0, index), fontPath.substring(index + 1)} : new String[]{"", fontPath};
                String type = split[0];
                String path = split[1];

                URL fontUrl = URL.valueOf(fontPath);
                String tag = fontUrl.getParam(URL.PARAM_TAG_KEY, null);
                tacBuilder.addFont(new cn.cikian.captcha.resource.common.model.dto.Resource(type, path, tag));
            }
        }
        ImageCaptchaApplication target = tacBuilder.build();
        if (prop.getSecondary() != null && Boolean.TRUE.equals(prop.getSecondary().getEnabled())) {
            // 一个简单的二次验证
            target = new SecondaryVerificationApplication(target, prop.getSecondary());
        }
        return target;
    }

}
