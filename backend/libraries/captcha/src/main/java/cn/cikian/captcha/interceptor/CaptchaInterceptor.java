package cn.cikian.captcha.interceptor;

import cn.cikian.captcha.application.vo.ImageCaptchaVO;
import cn.cikian.captcha.common.AnyMap;
import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.generator.AbstractImageCaptchaGenerator;
import cn.cikian.captcha.generator.common.model.dto.CaptchaExchange;
import cn.cikian.captcha.generator.common.model.dto.GenerateParam;
import cn.cikian.captcha.generator.common.model.dto.ImageCaptchaInfo;
import cn.cikian.captcha.validator.common.model.dto.MatchParam;

// ============================ 拦截器执行顺序 ============================

//  =================== 生成验证码 ===================
//          beforeGenerateCaptcha(...) ↓
//          beforeGenerateCaptchaImage(...) ↓
//          beforeWrapImageCaptchaInfo(...) ↓
//          afterGenerateCaptchaImage(...) ↓
//          beforeGenerateImageCaptchaValidData(...) ↓
//          afterGenerateImageCaptchaValidData(...) ↓
//          afterGenerateCaptcha(...) ↓
//  =================== 验证码校验 ===================
//          beforeValid(...) ↓
//          afterValid(...) ↓

// ============================ 拦截器执行顺序 ============================

/**
 * <p>
 * 验证码拦截器
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public interface CaptchaInterceptor {

    default String getName() {
        return "interceptor";
    }

    default Context createContext() {
        return new Context(getName(), null, -1, 1, EmptyCaptchaInterceptor.INSTANCE);
    }

    default ApiResponse<ImageCaptchaVO> beforeGenerateCaptcha(Context context, String type, GenerateParam param) {
        return null;
    }

    default ApiResponse<ImageCaptchaVO> beforeGenerateImageCaptchaValidData(Context context, String type, ImageCaptchaInfo imageCaptchaInfo) {
        return null;
    }

    default void afterGenerateImageCaptchaValidData(Context context, String type, ImageCaptchaInfo imageCaptchaInfo, AnyMap validData) {
    }

    default void afterGenerateCaptcha(Context context, String type, ImageCaptchaInfo imageCaptchaInfo, ApiResponse<ImageCaptchaVO> captchaResponse) {
    }

    default ApiResponse<?> beforeValid(Context context, String type, MatchParam matchParam, AnyMap validData) {
        Object preReturn = context.getPreReturnData();
        if (preReturn != null) {
            return (ApiResponse<?>) preReturn;
        }
        return ApiResponse.ofSuccess();
    }

    default ApiResponse<?> afterValid(Context context, String type, MatchParam matchParam, AnyMap validData, ApiResponse<?> basicValid) {
        Object preReturn = context.getPreReturnData();
        if (preReturn != null) {
            return (ApiResponse<?>) preReturn;
        }
        return ApiResponse.ofSuccess();
    }

    default ImageCaptchaInfo beforeGenerateCaptchaImage(Context context, CaptchaExchange captchaExchange, AbstractImageCaptchaGenerator generator) {
        return null;
    }

    default void beforeWrapImageCaptchaInfo(Context context, CaptchaExchange captchaExchange, AbstractImageCaptchaGenerator generator) {

    }

    default void afterGenerateCaptchaImage(Context context, CaptchaExchange captchaExchange, ImageCaptchaInfo imageCaptchaInfo, AbstractImageCaptchaGenerator generator) {

    }
}
