package cn.cikian.captcha.server.common;

/**
 * <p>
 * 服务端业务错误码与 HTTP 状态映射
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public enum ErrorCode {

    SUCCESS(200, 200, "OK"),
    INVALID_PARAM(403, 400, "无效参数"),
    EXPIRED(4000, 200, "已失效"),
    BASIC_CHECK_FAIL(4001, 200, "基础校验失败"),
    UNAUTHORIZED(4010, 401, "签名校验失败"),
    FORBIDDEN(4030, 403, "应用不可用"),
    QUOTA_EXCEEDED(4290, 429, "配额超限"),
    INTERNAL_ERROR(5000, 500, "内部错误"),
    ADMIN_UNAUTHORIZED(4011, 401, "管理端未授权"),
    ADMIN_FORBIDDEN(4031, 403, "管理端 IP 不允许"),

    /* ---------------- 客户门户 ---------------- */
    PORTAL_UNAUTHORIZED(4012, 401, "未登录或登录已过期"),
    PORTAL_FORBIDDEN(4032, 403, "无权限访问"),
    EMAIL_CODE_INVALID(4100, 200, "验证码错误或已过期"),
    LOGIN_FAILED(4101, 200, "邮箱或密码错误"),
    ACCOUNT_LOCKED(4102, 200, "尝试次数过多，账号已临时锁定"),
    ACCOUNT_DISABLED(4103, 403, "账号已被禁用"),
    CAPTCHA_REQUIRED(4104, 200, "请先完成人机验证"),
    CAPTCHA_INVALID(4105, 200, "人机验证已失效，请重试"),
    APP_LIMIT_REACHED(4106, 200, "应用数量已达套餐上限"),
    RESOURCE_NOT_FOUND(4107, 404, "资源不存在"),
    EMAIL_ALREADY_REGISTERED(4108, 200, "该邮箱已注册"),
    PLAN_UNAVAILABLE(4109, 200, "套餐不可用"),
    EMAIL_SEND_FAILED(4110, 200, "验证码发送失败，请稍后重试"),
    RATE_LIMITED(4291, 429, "请求过于频繁，请稍后再试");

    private final int code;
    private final int httpStatus;
    private final String defaultMessage;

    ErrorCode(int code, int httpStatus, String defaultMessage) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.defaultMessage = defaultMessage;
    }

    public int getCode() {
        return code;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
