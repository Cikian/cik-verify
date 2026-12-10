package cn.cikian.captcha.common.exception;

/**
 * <p>
 * 图片验证码异常
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class ImageCaptchaException extends RuntimeException{
    public ImageCaptchaException() {
    }

    public ImageCaptchaException(String message) {
        super(message);
    }

    public ImageCaptchaException(String message, Throwable cause) {
        super(message, cause);
    }

    public ImageCaptchaException(Throwable cause) {
        super(cause);
    }

    public ImageCaptchaException(String message, Throwable cause, boolean enableSuppression, boolean writableStackTrace) {
        super(message, cause, enableSuppression, writableStackTrace);
    }
}
