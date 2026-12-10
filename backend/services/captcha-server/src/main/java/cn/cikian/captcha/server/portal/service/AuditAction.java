package cn.cikian.captcha.server.portal.service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * <p>
 * 操作审计动作：代码值稳定，中文标签用于管理端/门户展示
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public enum AuditAction {

    USER_REGISTER("注册账号"),
    USER_LOGIN("登录"),
    USER_LOGIN_FAILED("登录失败"),
    USER_LOGOUT("退出登录"),
    USER_LOGOUT_ALL("退出所有设备"),
    USER_PASSWORD_CHANGE("修改密码"),
    USER_PASSWORD_CHANGE_FAILED("修改密码失败"),
    USER_PASSWORD_RESET("重置密码"),
    EMAIL_CODE_SEND("发送邮箱验证码"),

    APP_CREATE("创建应用"),
    APP_UPDATE("重命名应用"),
    APP_ENABLE("启用应用"),
    APP_DISABLE("停用应用"),
    APP_DELETE("删除应用"),
    APP_SECRET_ROTATE("轮换密钥"),

    USER_ENABLE("启用用户"),
    USER_DISABLE("禁用用户"),
    USER_PLAN_CHANGE("调整用户套餐"),

    PLAN_CREATE("创建套餐"),
    PLAN_UPDATE("更新套餐"),
    PLAN_DELETE("删除套餐"),
    PLAN_ENABLE("启用套餐"),
    PLAN_DISABLE("停用套餐"),

    RESOURCE_UPLOAD("上传背景图"),
    RESOURCE_BATCH_UPLOAD("批量上传背景图"),
    RESOURCE_ENABLE("启用资源"),
    RESOURCE_DISABLE("停用资源"),
    RESOURCE_DELETE("删除资源"),
    RESOURCE_SETTINGS_UPDATE("更新资源设置"),

    ADMIN_APP_CREATE("管理端创建应用"),
    ADMIN_APP_UPDATE("管理端更新应用"),
    ADMIN_APP_DELETE("管理端删除应用"),
    ADMIN_APP_ENABLE("管理端启用应用"),
    ADMIN_APP_DISABLE("管理端停用应用"),
    ADMIN_APP_SECRET_ROTATE("管理端轮换密钥");

    private static final Map<String, AuditAction> BY_CODE = new LinkedHashMap<>();

    static {
        Arrays.stream(values()).forEach(action -> BY_CODE.put(action.name(), action));
    }

    private final String label;

    AuditAction(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static Optional<AuditAction> fromCode(String code) {
        return code == null ? Optional.empty() : Optional.ofNullable(BY_CODE.get(code));
    }

    public static String labelOf(String code) {
        return fromCode(code).map(AuditAction::label).orElse(code == null ? "未知操作" : code);
    }
}
