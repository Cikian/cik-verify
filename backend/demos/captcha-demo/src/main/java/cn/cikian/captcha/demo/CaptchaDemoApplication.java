package cn.cikian.captcha.demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * <p>
 * 验证码服务本地演示项目启动类
 * </p>
 *
 * <p>
 * 启动后访问 <a href="http://127.0.0.1:8090">http://127.0.0.1:8090</a>：
 * 页面通过本应用（下游 BFF）自动注册的 {@code /api/captcha/challenge}、
 * {@code /api/captcha/verify} 代理调用验证码服务，验证成功后拿到一次性 ticket，
 * 再提交到业务接口 {@code /api/demo/send-code} 消费。
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@SpringBootApplication
public class CaptchaDemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(CaptchaDemoApplication.class, args);
    }
}
