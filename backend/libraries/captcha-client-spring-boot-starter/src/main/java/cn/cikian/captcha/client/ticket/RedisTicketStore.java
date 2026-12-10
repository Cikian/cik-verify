package cn.cikian.captcha.client.ticket;

import cn.cikian.captcha.client.crydis.CrydisSupport;
import cn.cikian.crydis.service.Crydis;
import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * <p>
 * Redis ticket 存储：使用 crydis 访问项目自己的 Redis，无需宿主引入 spring-data-redis
 * </p>
 *
 * <p>说明：</p>
 * <ul>
 *   <li>crydis 的过期精度为秒且要求不小于 1 秒，{@link Duration} 统一用
 *       {@link CrydisSupport#toRedisSeconds(long, TimeUnit)} 兜底；</li>
 *   <li>{@link #consume(String, String)} 原实现依赖 Lua 脚本做 GET+DEL 原子消费，
 *       crydis 不提供脚本能力，这里改用 {@code GETSET} 占位 + {@code DEL}：
 *       GETSET 是原子的，并发下只有一个调用方能拿到原值，其余调用方拿到占位符并按未命中处理，
 *       与"一次性消费"的语义等价（兼容 Redis 3.0，不使用 GETDEL）。</li>
 * </ul>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class RedisTicketStore implements TicketStore {

    private static final Logger log = LoggerFactory.getLogger(RedisTicketStore.class);

    private static final String KEY_PREFIX = "captcha:ticket:";

    /**
     * 一次性消费的占位符：GETSET 认领成功后写入，随后立即 DEL。
     * 取值不是合法 JSON，即使 DEL 失败也不会被误解析成业务数据。
     */
    private static final String CLAIM_MARKER = "__cik_captcha_claimed__";

    private final Gson gson = new Gson();

    /**
     * 连接池由 crydis 统一管理（见 {@link CrydisSupport}），因此无需注入任何 Redis 客户端。
     */
    public RedisTicketStore() {
    }

    @Override
    public void save(String appId, String ticket, TicketValue value, Duration ttl) {
        try {
            Crydis.set(key(appId, ticket), gson.toJson(value),
                    CrydisSupport.toRedisSeconds(ttl.toMillis(), TimeUnit.MILLISECONDS), TimeUnit.SECONDS);
        } catch (RuntimeException e) {
            throw new TicketStoreUnavailableException("ticket 存储不可用", e);
        }
    }

    @Override
    public TicketValue consume(String appId, String ticket) {
        String key = key(appId, ticket);
        try {
            String json = Crydis.getSet(key, CLAIM_MARKER);
            deleteQuietly(key);
            return parse(json);
        } catch (RuntimeException e) {
            throw new TicketStoreUnavailableException("ticket 存储不可用", e);
        }
    }

    @Override
    public TicketValue peek(String appId, String ticket) {
        try {
            return parse(Crydis.get(key(appId, ticket)));
        } catch (RuntimeException e) {
            throw new TicketStoreUnavailableException("ticket 存储不可用", e);
        }
    }

    /**
     * 尽力删除已认领的 key：删除失败不影响"已消费"语义——占位符不是合法 JSON，
     * 后续读取一律按未命中处理，key 到期后由 Redis 自动清理。
     */
    private void deleteQuietly(String key) {
        try {
            Crydis.delete(key);
        } catch (RuntimeException e) {
            log.warn("删除已消费的 ticket key 失败，等待过期自动清理");
        }
    }

    private TicketValue parse(String json) {
        if (json == null || json.isEmpty() || CLAIM_MARKER.equals(json)) {
            return null;
        }
        try {
            return gson.fromJson(json, TicketValue.class);
        } catch (JsonSyntaxException e) {
            return null;
        }
    }

    private String key(String appId, String ticket) {
        return KEY_PREFIX + appId + ":" + ticket;
    }
}
