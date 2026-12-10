package cn.cikian.captcha.server.portal.common;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * <p>
 * 门户时间格式化：对外统一 ISO-8601 带时区偏移（如 2026-10-19T23:30:00+08:00）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class PortalTime {

    private static final DateTimeFormatter ISO_OFFSET =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private PortalTime() {
    }

    public static String iso(Instant instant) {
        return instant == null ? null : ISO_OFFSET.format(instant.atZone(ZoneId.systemDefault()));
    }

    public static String iso(Instant instant, ZoneId zone) {
        if (instant == null) {
            return null;
        }
        return ISO_OFFSET.format(instant.atZone(zone == null ? ZoneId.systemDefault() : zone));
    }
}
