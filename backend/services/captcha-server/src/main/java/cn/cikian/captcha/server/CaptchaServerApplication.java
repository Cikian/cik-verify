package cn.cikian.captcha.server;

import cn.cikian.captcha.server.config.DotenvLoader;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * <p>
 * 多租户验证码服务启动类
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@SpringBootApplication
public class CaptchaServerApplication {

    public static void main(String[] args) {
        // 本地开发：优先读取工作目录下的 .env（已存在的环境变量优先；prod 环境自动跳过）
        DotenvLoader.load(args);
        SpringApplication.run(CaptchaServerApplication.class, args);
    }
}
