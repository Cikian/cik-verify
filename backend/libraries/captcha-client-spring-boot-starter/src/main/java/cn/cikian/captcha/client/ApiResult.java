package cn.cikian.captcha.client;

/**
 * <p>
 * 与验证码服务一致的响应封装
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public record ApiResult<T>(int code, String msg, T data) {

    public static final int CODE_SUCCESS = 200;

    public boolean isSuccess() {
        return code == CODE_SUCCESS;
    }

    public static <T> ApiResult<T> success(T data) {
        return new ApiResult<>(CODE_SUCCESS, "OK", data);
    }

    public static <T> ApiResult<T> error(int code, String msg) {
        return new ApiResult<>(code, msg, null);
    }
}
