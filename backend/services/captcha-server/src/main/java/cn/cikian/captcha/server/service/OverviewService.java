package cn.cikian.captcha.server.service;

import cn.cikian.captcha.server.config.AppRegistry;
import cn.cikian.crydis.service.Crydis;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.lang.management.ManagementFactory;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * <p>
 * 服务总览：版本、启动时间、应用数、Redis 状态
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Service
public class OverviewService {

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private final AppRegistry appRegistry;
    private final Clock clock;
    private final String version;
    private final Instant startedAt;

    public OverviewService(AppRegistry appRegistry, Clock clock,
                           @Value("${captcha-server.version:1.0.0}") String version) {
        this.appRegistry = appRegistry;
        this.clock = clock;
        this.version = version;
        this.startedAt = Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime());
    }

    public Overview view() {
        Instant now = clock.instant();
        ZoneId zone = clock.getZone();
        return new Overview(version,
                TIME_FORMAT.format(startedAt.atZone(zone)),
                Math.max(0L, now.getEpochSecond() - startedAt.getEpochSecond()),
                TIME_FORMAT.format(now.atZone(zone)),
                appRegistry.size(), appRegistry.enabledCount(), redisStatus());
    }

    private String redisStatus() {
        try {
            Crydis.exists("captcha:health:probe");
            return "UP";
        } catch (RuntimeException e) {
            return "DOWN";
        }
    }

    /**
     * <p>
     * 总览视图
     * </p>
     */
    public record Overview(String version, String startedAt, long uptimeSeconds, String serverTime,
                           int appCount, long enabledAppCount, String redis) {
    }
}
