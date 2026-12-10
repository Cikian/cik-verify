package cn.cikian.captcha.server.common;

/**
 * <p>
 * 请求级上下文常量
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public final class RequestContext {

    public static final String APP_ID = "captcha.appId";
    public static final String APP = "captcha.app";
    public static final String CLIENT_IP = "captcha.clientIp";
    /** 已认证的管理端用户名 */
    public static final String ADMIN_USERNAME = "captcha.adminUsername";
    /** 已认证的管理端会话过期时间（可能为空，静态 token 无过期） */
    public static final String ADMIN_SESSION_EXPIRES_AT = "captcha.adminSessionExpiresAt";
    /** 本次请求携带的管理端原始 token（仅用于 logout 清理会话） */
    public static final String ADMIN_TOKEN = "captcha.adminToken";

    private RequestContext() {
    }
}
