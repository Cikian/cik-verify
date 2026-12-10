package cn.cikian.captcha.server.service;

/**
 * <p>
 * 配额检查结果
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public final class QuotaResult {

    private final boolean allowed;
    private final boolean dailyExceeded;
    private final long minuteCount;
    private final long dayCount;

    public QuotaResult(boolean allowed, boolean dailyExceeded, long minuteCount, long dayCount) {
        this.allowed = allowed;
        this.dailyExceeded = dailyExceeded;
        this.minuteCount = minuteCount;
        this.dayCount = dayCount;
    }

    public boolean isAllowed() {
        return allowed;
    }

    public boolean isDailyExceeded() {
        return dailyExceeded;
    }

    public long getMinuteCount() {
        return minuteCount;
    }

    public long getDayCount() {
        return dayCount;
    }
}
