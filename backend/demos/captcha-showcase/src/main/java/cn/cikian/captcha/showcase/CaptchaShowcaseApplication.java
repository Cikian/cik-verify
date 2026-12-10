package cn.cikian.captcha.showcase;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * <p>
 * 线上验证码类型展示 Demo：所有验证码类型共用一个页面，真实调用线上验证码服务
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@SpringBootApplication
public class CaptchaShowcaseApplication {

    public static void main(String[] args) {
        SpringApplication.run(CaptchaShowcaseApplication.class, args);
    }
}
