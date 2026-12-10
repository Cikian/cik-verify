package cn.cikian.captcha.server.web;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;

/**
 * <p>
 * 管理面时间格式化：与管理接口契约一致，输出带时区偏移的本地时间
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class AdminTime {

    private static final DateTimeFormatter FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private AdminTime() {
    }

    public static String format(Instant instant, Clock clock) {
        return instant == null ? null : FORMAT.format(instant.atZone(clock.getZone()));
    }
}
