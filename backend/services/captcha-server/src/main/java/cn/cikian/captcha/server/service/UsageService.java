package cn.cikian.captcha.server.service;

import cn.cikian.crydis.service.Crydis;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * <p>
 * 用量统计：读取 Redis 日计数器（challenge/verify）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Service
public class UsageService {

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final String CHALLENGE_KEY_PREFIX = "captcha:quota:app:";
    private static final String VERIFY_KEY_PREFIX = "captcha:quota:app:";

    private final Clock clock;

    public UsageService(Clock clock) {
        this.clock = clock;
    }

    public List<DailyUsage> query(String appId, LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to)) {
            throw new IllegalArgumentException("日期范围非法");
        }
        if (from.plusDays(31).isBefore(to)) {
            throw new IllegalArgumentException("查询范围不能超过 31 天");
        }
        LocalDate today = LocalDate.now(clock);
        List<DailyUsage> result = new ArrayList<>();
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            String day = DAY_FORMAT.format(date);
            long challenge = readCounter(CHALLENGE_KEY_PREFIX + appId + ":" + day);
            long verify = readCounter(VERIFY_KEY_PREFIX + appId + ":verify:" + day);
            result.add(new DailyUsage(date, challenge, verify));
        }
        return result;
    }

    private long readCounter(String key) {
        try {
            String value = Crydis.get(key);
            return value == null ? 0L : Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0L;
        } catch (RuntimeException e) {
            throw new cn.cikian.captcha.server.common.ApiException(
                    cn.cikian.captcha.server.common.ErrorCode.INTERNAL_ERROR, "用量服务不可用");
        }
    }

    /**
     * <p>
     * 单日用量
     * </p>
     */
    public record DailyUsage(LocalDate date, long challenge, long verify) {
    }
}
