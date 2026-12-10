package cn.cikian.captcha.client.ticket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * <p>
 * 内存 ticket 存储：仅用于本地开发/单机测试，生产必须使用 Redis
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class MemoryTicketStore implements TicketStore {

    private static final Logger log = LoggerFactory.getLogger(MemoryTicketStore.class);

    private final Map<String, Entry> tickets = new ConcurrentHashMap<>();
    private final Clock clock;

    public MemoryTicketStore() {
        this(Clock.systemUTC());
    }

    MemoryTicketStore(Clock clock) {
        this.clock = clock;
        log.warn("ck.captcha.ticket-store=memory：仅限本地开发，生产环境必须使用 redis");
    }

    @Override
    public void save(String appId, String ticket, TicketValue value, Duration ttl) {
        cleanup();
        tickets.put(key(appId, ticket), new Entry(value, clock.millis() + ttl.toMillis()));
    }

    @Override
    public TicketValue consume(String appId, String ticket) {
        Entry entry = tickets.remove(key(appId, ticket));
        if (entry == null || entry.expiresAt <= clock.millis()) {
            return null;
        }
        return entry.value;
    }

    @Override
    public TicketValue peek(String appId, String ticket) {
        Entry entry = tickets.get(key(appId, ticket));
        if (entry == null || entry.expiresAt <= clock.millis()) {
            return null;
        }
        return entry.value;
    }

    private void cleanup() {
        long now = clock.millis();
        tickets.entrySet().removeIf(entry -> entry.getValue().expiresAt <= now);
    }

    private String key(String appId, String ticket) {
        return appId + ":" + ticket;
    }

    private record Entry(TicketValue value, long expiresAt) {
    }
}
