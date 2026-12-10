package cn.cikian.captcha.client.ticket;

import cn.cikian.crydis.model.CrydisConfiguration;
import cn.cikian.crydis.service.Crydis;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * <p>
 * Redis ticket 存储测试：crydis GETSET 占位 + DEL 一次性消费（兼容 Redis 3.0，无 Lua）
 * </p>
 *
 * <p>集成测试使用本机 Redis 的 {@code database=15}，用例前后执行 scan+delete 清理，
 * 不要指向生产库。</p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
class RedisTicketStoreTest {

    private static final String HOST = "127.0.0.1";
    private static final int PORT = 6379;
    private static final int DATABASE = 15;

    private RedisTicketStore store;

    @BeforeAll
    static void init() {
        Assumptions.assumeTrue(redisAvailable(), "本地 Redis 不可用，跳过");
        CrydisConfiguration configuration = new CrydisConfiguration();
        configuration.setHost(HOST);
        configuration.setPort(PORT);
        configuration.setDatabase(DATABASE);
        configuration.setTimeout(2000);
        Crydis.init(configuration);
    }

    @AfterAll
    static void destroy() {
        if (Crydis.getRedisClient() == null) {
            return;
        }
        try {
            flush();
        } catch (RuntimeException ignored) {
            // ignore
        }
        Crydis.destroy();
    }

    @BeforeEach
    void prepare() {
        flush();
        store = new RedisTicketStore();
    }

    @Test
    void shouldSavePeekAndConsumeAtomically() {
        String ticket = UUID.randomUUID().toString().replace("-", "");
        TicketValue value = new TicketValue("1.2.3.4", "ua-hash", System.currentTimeMillis());
        store.save("demo-app", ticket, value, Duration.ofSeconds(30));
        assertNotNull(store.peek("demo-app", ticket));
        TicketValue consumed = store.consume("demo-app", ticket);
        assertNotNull(consumed);
        assertEquals("1.2.3.4", consumed.ip());
        assertNull(store.consume("demo-app", ticket), "二次消费必须失败");
    }

    @Test
    void unknownTicketShouldReturnNull() {
        assertNull(store.consume("demo-app", "not-exists"));
        assertNull(store.peek("demo-app", "not-exists"));
    }

    /**
     * 清理测试库：crydis 没有 flushdb，用 scan("*") + delete 替代（仅测试使用）。
     */
    private static void flush() {
        Set<String> keys = Crydis.scan("*");
        if (keys != null && !keys.isEmpty()) {
            Crydis.delete(keys.toArray(new String[0]));
        }
    }

    private static boolean redisAvailable() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(HOST, PORT), 500);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
