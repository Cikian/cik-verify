package cn.cikian.captcha.server.portal.web;

/**
 * <p>
 * 门户接口请求体：字段名与《用户端接口文档 v1》完全一致
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class PortalRequests {

    private PortalRequests() {
    }

    public record EmailCode(String email, String purpose, String captchaTicket) {
    }

    public record Register(String email, String code, String password, String nickname) {
    }

    public record Login(String email, String password, String captchaTicket) {
    }

    public record ResetPassword(String email, String code, String password) {
    }

    public record ChangePassword(String currentPassword, String newPassword) {
    }

    public record CreateApp(String name) {
    }

    public record UpdateApp(String name) {
    }
}
