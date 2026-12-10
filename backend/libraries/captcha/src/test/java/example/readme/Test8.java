package example.readme;

import cn.cikian.captcha.common.constant.CaptchaTypeConstant;
import cn.cikian.captcha.generator.ImageCaptchaGenerator;
import cn.cikian.captcha.generator.common.model.dto.ImageCaptchaInfo;
import cn.cikian.captcha.generator.impl.CacheImageCaptchaGenerator;
import cn.cikian.captcha.generator.impl.MultiImageCaptchaGenerator;
import cn.cikian.captcha.generator.impl.transform.Base64ImageTransform;
import cn.cikian.captcha.resource.ImageCaptchaResourceManager;
import cn.cikian.captcha.resource.impl.DefaultImageCaptchaResourceManager;

/**
 * <p>
 * 验证码预生成缓存示例
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class Test8 {
    public static void main(String[] args) throws InterruptedException {
        // 使用 CacheSliderCaptchaGenerator 对滑块验证码进行缓存，使其提前生成滑块图片
        // 参数一: 真正实现 滑块的 SliderCaptchaGenerator
        // 参数二: 默认提前缓存多少个
        // 参数三: 出错后 等待xx时间再进行生成
        // 参数四: 检查时间间隔
        ImageCaptchaResourceManager imageCaptchaResourceManager = new DefaultImageCaptchaResourceManager();
        ImageCaptchaGenerator imageCaptchaGenerator = new CacheImageCaptchaGenerator(new MultiImageCaptchaGenerator(imageCaptchaResourceManager,new Base64ImageTransform()), 10, 1000, 100);
        imageCaptchaGenerator.init();
        // 生成滑块图片
        ImageCaptchaInfo slideImageInfo = imageCaptchaGenerator.generateCaptchaImage(CaptchaTypeConstant.SLIDER);
        // 获取背景图片的base64
        String backgroundImage = slideImageInfo.getBackgroundImage();
        // 获取滑块图片
        String sliderImage = slideImageInfo.getTemplateImage();
        System.out.println(slideImageInfo);
    }
}
