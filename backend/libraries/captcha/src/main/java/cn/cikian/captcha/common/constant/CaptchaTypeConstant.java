package cn.cikian.captcha.common.constant;

/**
 * <p>
 * 验证码类型常量
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public interface CaptchaTypeConstant {

    /** 滑块. */
    String SLIDER = "SLIDER";
    /** 旋转. */
    String ROTATE = "ROTATE";
    /** 拼接. */
    String CONCAT = "CONCAT";
    /** 文字图片点选. */
    String WORD_IMAGE_CLICK = "WORD_IMAGE_CLICK";
    /** 工作量证明.*/
    String POW = "POW";
}
