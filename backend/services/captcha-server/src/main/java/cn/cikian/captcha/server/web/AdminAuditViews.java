package cn.cikian.captcha.server.web;

/**
 * <p>
 * 管理面操作审计视图：动作编码 + 中文标签
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class AdminAuditViews {

    private AdminAuditViews() {
    }

    public record AuditItem(long id, String email, String actor, String action,
                            String actionLabel, String target, String ip, String detail,
                            String createdAt) {
    }
}
