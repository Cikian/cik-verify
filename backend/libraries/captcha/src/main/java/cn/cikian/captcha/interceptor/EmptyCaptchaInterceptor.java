package cn.cikian.captcha.interceptor;

/**
 * <p>
 * 空验证码拦截器，不做任何处理
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class EmptyCaptchaInterceptor implements CaptchaInterceptor{

    public static EmptyCaptchaInterceptor INSTANCE = new EmptyCaptchaInterceptor();

}
