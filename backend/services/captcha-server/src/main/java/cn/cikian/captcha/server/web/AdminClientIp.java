package cn.cikian.captcha.server.web;

import cn.cikian.captcha.server.common.ClientIpResolver;
import cn.cikian.captcha.server.common.RequestContext;
import jakarta.servlet.http.HttpServletRequest;

/**
 * <p>
 * 管理动作审计 IP 解析：优先使用鉴权过滤器写入的客户端 IP，缺失时按可信代理规则回退到 remoteAddr
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
final class AdminClientIp {

    private static final String UNKNOWN = "unknown";

    private AdminClientIp() {
    }

    static String resolve(HttpServletRequest request, ClientIpResolver resolver) {
        if (request != null) {
            Object value = request.getAttribute(RequestContext.CLIENT_IP);
            if (value != null && !String.valueOf(value).isBlank()) {
                return String.valueOf(value);
            }
        }
        if (resolver == null || request == null) {
            return UNKNOWN;
        }
        String resolved = resolver.resolve(request.getRemoteAddr(), request.getHeader("X-Forwarded-For"));
        return resolved == null || resolved.isBlank() ? UNKNOWN : resolved;
    }
}
