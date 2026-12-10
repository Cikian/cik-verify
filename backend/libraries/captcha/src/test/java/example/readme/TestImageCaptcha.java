package example.readme;

import cn.cikian.captcha.common.constant.CaptchaTypeConstant;
import cn.cikian.captcha.resource.CrudResourceStore;
import cn.cikian.captcha.resource.ImageCaptchaResourceManager;
import cn.cikian.captcha.resource.ResourceStore;
import cn.cikian.captcha.resource.common.model.dto.Resource;
import cn.cikian.captcha.resource.impl.DefaultImageCaptchaResourceManager;
import cn.cikian.captcha.resource.impl.provider.ClassPathResourceProvider;
import cn.cikian.captcha.resource.impl.provider.URLResourceProvider;

/**
 * <p>
 * 图片资源添加示例
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class TestImageCaptcha {
    public static void main(String[] args) {
        ImageCaptchaResourceManager imageCaptchaResourceManager = new DefaultImageCaptchaResourceManager();
        // 通过资源管理器或者资源存储器
        CrudResourceStore resourceStore = (CrudResourceStore) imageCaptchaResourceManager.getResourceStore();
        // 添加classpath目录下的 aa.jpg 图片
        resourceStore.addResource(CaptchaTypeConstant.SLIDER, new Resource(ClassPathResourceProvider.NAME, "/aa.jpg"));
        // 添加远程url图片资源
        resourceStore.addResource(CaptchaTypeConstant.SLIDER,new Resource(URLResourceProvider.NAME, "http://www.xx.com/aa.jpg"));
        // 内置了通过url 和 classpath读取图片资源，如果想扩展可实现 ResourceProvider 接口，进行自定义扩展
    }
}
