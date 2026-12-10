package cn.cikian.captcha.server;

import cn.cikian.captcha.application.ImageCaptchaApplication;
import cn.cikian.captcha.application.vo.ImageCaptchaVO;
import cn.cikian.captcha.common.constant.CaptchaTypeConstant;
import cn.cikian.captcha.common.response.ApiResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 验证 Spring Boot 4 与既有验证码 starter 的运行时兼容性
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "captcha.local-cache-enabled=false"
})
class StarterCompatibilityTest {

    @Autowired
    private ImageCaptchaApplication imageCaptchaApplication;

    @Test
    void shouldGenerateSliderCaptchaUnderSpringBoot4() {
        ApiResponse<ImageCaptchaVO> response = imageCaptchaApplication.generateCaptcha(CaptchaTypeConstant.SLIDER);
        assertEquals(200, response.getCode());
        assertNotNull(response.getData());
        assertNotNull(response.getData().getId());
        assertTrue(response.getData().getId().startsWith(CaptchaTypeConstant.SLIDER + "_"));
        assertNotNull(response.getData().getBackgroundImage());
        assertTrue(response.getData().getBackgroundImage().startsWith("data:image/"));
    }
}
