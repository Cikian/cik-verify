package cn.cikian.captcha.server.portal.common;

import cn.cikian.captcha.server.common.ApiException;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * <p>
 * 门户入参校验：邮箱、密码、昵称、应用名称；只返回稳定的中文错误信息
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class PortalValidators {

    /** 邮箱最大长度与 captcha_user.email 列一致 */
    public static final int EMAIL_MAX_LENGTH = 190;
    public static final int PASSWORD_MIN_LENGTH = 8;
    public static final int PASSWORD_MAX_LENGTH = 64;
    public static final int NICKNAME_MAX_LENGTH = 64;
    public static final int APP_NAME_MIN_LENGTH = 1;
    /** appId 中随机后缀长度（前缀之外） */
    public static final int APP_ID_RANDOM_LENGTH = 8;

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$");
    private static final Pattern APP_NAME_PATTERN =
            Pattern.compile("^[\\p{IsHan}A-Za-z0-9 ._-]+$");
    private static final Pattern CODE_PATTERN = Pattern.compile("^[0-9]{6}$");

    private PortalValidators() {
    }

    /**
     * 校验并规范化邮箱；非法时抛 403/参数非法
     */
    public static String requireEmail(String email) {
        String normalized = normalizeEmailOrNull(email);
        if (normalized == null) {
            throw ApiException.invalidParam("邮箱格式不正确");
        }
        return normalized;
    }

    /**
     * 规范化邮箱，非法返回 null（登录失败等场景不泄露参数问题）
     */
    public static String normalizeEmailOrNull(String email) {
        if (email == null) {
            return null;
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty() || normalized.length() > EMAIL_MAX_LENGTH
                || !EMAIL_PATTERN.matcher(normalized).matches()) {
            return null;
        }
        return normalized;
    }

    /**
     * 密码规则：8~64 位，至少包含字母与数字
     */
    public static void validatePassword(String password) {
        if (password == null || password.length() < PASSWORD_MIN_LENGTH
                || password.length() > PASSWORD_MAX_LENGTH) {
            throw ApiException.invalidParam("密码长度必须为 " + PASSWORD_MIN_LENGTH + "~"
                    + PASSWORD_MAX_LENGTH + " 位");
        }
        boolean hasLetter = false;
        boolean hasDigit = false;
        for (int i = 0; i < password.length(); i++) {
            char c = password.charAt(i);
            if (c >= '0' && c <= '9') {
                hasDigit = true;
            } else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                hasLetter = true;
            }
        }
        if (!hasLetter || !hasDigit) {
            throw ApiException.invalidParam("密码必须同时包含字母和数字");
        }
    }

    /**
     * 昵称可选；为空返回 null
     */
    public static String normalizeNickname(String nickname) {
        if (nickname == null) {
            return null;
        }
        String value = nickname.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() > NICKNAME_MAX_LENGTH) {
            throw ApiException.invalidParam("昵称不能超过 " + NICKNAME_MAX_LENGTH + " 个字符");
        }
        return value;
    }

    /**
     * 应用名称：1~maxLength 字符，允许中文、字母、数字、空格与 - _ .
     */
    public static String requireAppName(String name, int maxLength) {
        if (name == null) {
            throw ApiException.invalidParam("应用名称不能为空");
        }
        String value = name.trim();
        int limit = Math.max(1, maxLength);
        if (value.length() < APP_NAME_MIN_LENGTH || value.length() > limit) {
            throw ApiException.invalidParam("应用名称长度必须为 1~" + limit + " 个字符");
        }
        if (!APP_NAME_PATTERN.matcher(value).matches()) {
            throw ApiException.invalidParam("应用名称只能包含中文、字母、数字、空格与 - _ .");
        }
        return value;
    }

    public static boolean isSixDigitCode(String code) {
        return code != null && CODE_PATTERN.matcher(code).matches();
    }
}
