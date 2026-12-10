package cn.cikian.captcha.common.util;

/**
 * <p>
 * UUID 生成工具
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class UUIDUtils {

    public static String getUUID() {
        return java.util.UUID.randomUUID().toString().replace("-", "");
    }

}
