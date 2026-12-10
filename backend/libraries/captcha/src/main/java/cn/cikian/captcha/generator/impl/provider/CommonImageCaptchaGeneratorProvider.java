package cn.cikian.captcha.generator.impl.provider;

import cn.cikian.captcha.generator.ImageCaptchaGenerator;
import cn.cikian.captcha.generator.ImageCaptchaGeneratorProvider;
import cn.cikian.captcha.generator.ImageTransform;
import cn.cikian.captcha.interceptor.CaptchaInterceptor;
import cn.cikian.captcha.resource.ImageCaptchaResourceManager;

/**
 * <p>
 * 通用验证码生成器提供者
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class CommonImageCaptchaGeneratorProvider implements ImageCaptchaGeneratorProvider {

    private String type;
    private ImageCaptchaGeneratorProvider provider;

    public CommonImageCaptchaGeneratorProvider(String type, ImageCaptchaGeneratorProvider provider) {
        this.type = type;
        this.provider = provider;

    }

    @Override
    public ImageCaptchaGenerator get(ImageCaptchaResourceManager resourceManager, ImageTransform imageTransform, CaptchaInterceptor interceptor) {
        return provider.get(resourceManager, imageTransform,interceptor);
    }

    @Override
    public String getType() {
        return type;
    }
}
