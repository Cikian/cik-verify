package example.readme;

import cn.cikian.captcha.generator.ImageCaptchaGenerator;
import cn.cikian.captcha.generator.impl.MultiImageCaptchaGenerator;
import cn.cikian.captcha.generator.impl.transform.Base64ImageTransform;
import cn.cikian.captcha.resource.ImageCaptchaResourceManager;
import cn.cikian.captcha.resource.ResourceProvider;
import cn.cikian.captcha.resource.common.model.dto.Resource;
import cn.cikian.captcha.resource.impl.DefaultImageCaptchaResourceManager;

import java.io.InputStream;

/**
 * <p>
 * 自定义资源提供者示例
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class Test7 {
    public static void main(String[] args) {
        // 自定义 ResourceProvider
        ResourceProvider resourceProvider = new ResourceProvider() {
            @Override
            public InputStream getResourceInputStream(Resource data) {
                return null;
            }

            @Override
            public boolean supported(Resource type) {
                return false;
            }

            @Override
            public String getName() {
                return null;
            }
        };
        ImageCaptchaResourceManager imageCaptchaResourceManager = new DefaultImageCaptchaResourceManager();
        ImageCaptchaGenerator imageCaptchaGenerator = new MultiImageCaptchaGenerator(imageCaptchaResourceManager,new Base64ImageTransform()).init();
        // 注册
        imageCaptchaResourceManager.registerResourceProvider(resourceProvider);
    }
}
