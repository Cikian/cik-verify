package cn.cikian.captcha.server.portal.common;

import cn.cikian.captcha.server.portal.domain.PortalUser;
import cn.cikian.captcha.server.portal.domain.SessionRecord;
import jakarta.servlet.http.HttpServletRequest;

/**
 * <p>
 * 门户请求级上下文：由 PortalAuthFilter 写入，控制器/服务只读
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class PortalRequestContext {

    public static final String ATTR_USER = "portal.user";
    public static final String ATTR_SESSION = "portal.session";
    public static final String ATTR_TOKEN_HASH = "portal.tokenHash";
    public static final String ATTR_CLIENT_IP = "portal.clientIp";

    private PortalRequestContext() {
    }

    public static PortalUser user(HttpServletRequest request) {
        Object value = request == null ? null : request.getAttribute(ATTR_USER);
        return value instanceof PortalUser user ? user : null;
    }

    public static SessionRecord session(HttpServletRequest request) {
        Object value = request == null ? null : request.getAttribute(ATTR_SESSION);
        return value instanceof SessionRecord session ? session : null;
    }

    public static String tokenHash(HttpServletRequest request) {
        Object value = request == null ? null : request.getAttribute(ATTR_TOKEN_HASH);
        return value == null ? null : String.valueOf(value);
    }

    public static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return "";
        }
        Object value = request.getAttribute(ATTR_CLIENT_IP);
        if (value != null) {
            return String.valueOf(value);
        }
        String remote = request.getRemoteAddr();
        return remote == null ? "" : remote;
    }
}
