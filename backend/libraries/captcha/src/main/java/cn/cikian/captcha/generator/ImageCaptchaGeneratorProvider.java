package cn.cikian.captcha.generator;


import cn.cikian.captcha.interceptor.CaptchaInterceptor;
import cn.cikian.captcha.resource.ImageCaptchaResourceManager;

/**
 * <p>
 * 验证码生成器提供者
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public interface ImageCaptchaGeneratorProvider {

    /**
     * 生成/获取 ImageCaptchaGenerator
     *
     * @param resourceManager resourceManager
     * @param imageTransform imageTransform
     * @return ImageCaptchaGenerator
     */
    ImageCaptchaGenerator get(ImageCaptchaResourceManager resourceManager, ImageTransform imageTransform, CaptchaInterceptor interceptor);

    /**
     * 验证码类型
     *
     * @return String
     */
    default String getType() {
        return "unknown";
    }
}
