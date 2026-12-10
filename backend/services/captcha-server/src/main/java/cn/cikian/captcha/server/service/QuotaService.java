package cn.cikian.captcha.server.service;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.config.AppDefinition;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * <p>
 * 配额检查：超限返回 4290，并计算 Retry-After
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Service
public class QuotaService {

    private final QuotaStore quotaStore;
    private final Clock clock;

    public QuotaService(QuotaStore quotaStore, Clock clock) {
        this.quotaStore = quotaStore;
        this.clock = clock;
    }

    public QuotaResult checkChallenge(AppDefinition app) {
        return check(app, QuotaStore.Scope.CHALLENGE);
    }

    public QuotaResult checkVerify(AppDefinition app) {
        return check(app, QuotaStore.Scope.VERIFY);
    }

    private QuotaResult check(AppDefinition app, QuotaStore.Scope scope) {
        QuotaResult result = quotaStore.acquire(app.getAppId(), scope, app.getQuotas());
        if (!result.isAllowed()) {
            long retryAfter = result.isDailyExceeded()
                    ? secondsUntilNextDay() : secondsUntilNextMinute();
            throw new ApiException(ErrorCode.QUOTA_EXCEEDED, "配额超限，请稍后重试", retryAfter);
        }
        return result;
    }

    private long secondsUntilNextMinute() {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime next = now.truncatedTo(java.time.temporal.ChronoUnit.MINUTES).plusMinutes(1);
        return Math.max(1L, Duration.between(now, next).getSeconds());
    }

    private long secondsUntilNextDay() {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime next = now.toLocalDate().plusDays(1).atStartOfDay();
        return Math.max(1L, Duration.between(now, next).getSeconds());
    }
}
