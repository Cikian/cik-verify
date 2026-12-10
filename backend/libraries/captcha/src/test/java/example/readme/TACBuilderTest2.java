package example.readme;

import cn.cikian.captcha.application.ImageCaptchaApplication;
import cn.cikian.captcha.application.TACBuilder;
import cn.cikian.captcha.application.vo.ImageCaptchaVO;
import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.generator.common.model.dto.GenerateParam;
import cn.cikian.captcha.interceptor.CaptchaInterceptor;
import cn.cikian.captcha.interceptor.Context;
import cn.cikian.captcha.resource.common.model.dto.Resource;

import java.awt.*;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;

/**
 * <p>
 * TACBuilder 基础使用示例
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class TACBuilderTest2 {

    public static void main(String[] args) throws IOException, FontFormatException {
        ImageCaptchaApplication application = TACBuilder.builder()
                .addDefaultTemplate()
                .expire("default", 10000L)
                .expire("WORD_IMAGE_CLICK", 60000L)
                .addResource("SLIDER", new Resource("classpath", "META-INF/cut-image/resource/1.jpg"))
                .addResource("WORD_IMAGE_CLICK", new Resource("classpath", "META-INF/cut-image/resource/1.jpg"))
                .addResource("ROTATE", new Resource("classpath", "META-INF/cut-image/resource/1.jpg"))
                .build();
        ApiResponse<ImageCaptchaVO> response = application.generateCaptcha("SLIDER");
        System.out.println(response);

    }
}

