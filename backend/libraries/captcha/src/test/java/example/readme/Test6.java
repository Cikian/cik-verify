package example.readme;

import cn.cikian.captcha.common.constant.CaptchaTypeConstant;
import cn.cikian.captcha.generator.impl.StandardSliderImageCaptchaGenerator;
import cn.cikian.captcha.resource.CrudResourceStore;
import cn.cikian.captcha.resource.ImageCaptchaResourceManager;
import cn.cikian.captcha.resource.ResourceStore;
import cn.cikian.captcha.resource.common.model.dto.Resource;
import cn.cikian.captcha.resource.common.model.dto.ResourceMap;
import cn.cikian.captcha.resource.impl.DefaultImageCaptchaResourceManager;
import cn.cikian.captcha.resource.impl.provider.ClassPathResourceProvider;

/**
 * <p>
 * 自定义滑块模板示例
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class Test6 {
    public static void main(String[] args) {
        ImageCaptchaResourceManager imageCaptchaResourceManager = new DefaultImageCaptchaResourceManager();
        // 通过资源管理器或者资源存储器
        CrudResourceStore resourceStore = (CrudResourceStore) imageCaptchaResourceManager.getResourceStore();
        // 添加滑块验证码模板.模板图片由三张图片组成
        ResourceMap template1 = new ResourceMap("default", 4);
        template1.put(StandardSliderImageCaptchaGenerator.TEMPLATE_ACTIVE_IMAGE_NAME, new Resource(ClassPathResourceProvider.NAME, "/active.png"));
        template1.put(StandardSliderImageCaptchaGenerator.TEMPLATE_FIXED_IMAGE_NAME, new Resource(ClassPathResourceProvider.NAME, "/fixed.png"));
        resourceStore.addTemplate(CaptchaTypeConstant.SLIDER, template1);
        // 模板与三张图片组成 滑块、凹槽、背景图
        // 同样默认支持 classpath 和 url 两种获取图片资源， 如果想扩展可实现 ResourceProvider 接口，进行自定义扩展
    }
}
