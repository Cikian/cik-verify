package cn.cikian.captcha.server.service;

import cn.cikian.captcha.server.config.AppDefinition;
import cn.cikian.captcha.server.support.RedisTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Clock;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * Redis 3.0 兼容性测试：INCR 配额、分钟/日计数与 verify 独立计数
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "captcha.local-cache-enabled=false",
        "captcha-server.admin.enabled=false"
})
class RedisQuotaStoreTest {

    private RedisQuotaStore store;

    @BeforeEach
    void prepare() {
        RedisTestSupport.flush();
        store = new RedisQuotaStore(Clock.systemDefaultZone());
    }

    @Test
    void shouldEnforceMinuteLimit() {
        String appId = "quota-minute-" + UUID.randomUUID();
        AppDefinition.QuotaLimits limits = new AppDefinition.QuotaLimits(2, 2, 100);
        assertTrue(store.acquire(appId, QuotaStore.Scope.CHALLENGE, limits).isAllowed());
        assertTrue(store.acquire(appId, QuotaStore.Scope.CHALLENGE, limits).isAllowed());
        QuotaResult result = store.acquire(appId, QuotaStore.Scope.CHALLENGE, limits);
        assertFalse(result.isAllowed());
        assertFalse(result.isDailyExceeded());
        assertTrue(result.getMinuteCount() > 2);
    }

    @Test
    void shouldEnforceDailyLimit() {
        String appId = "quota-day-" + UUID.randomUUID();
        AppDefinition.QuotaLimits limits = new AppDefinition.QuotaLimits(100, 100, 2);
        assertTrue(store.acquire(appId, QuotaStore.Scope.CHALLENGE, limits).isAllowed());
        assertTrue(store.acquire(appId, QuotaStore.Scope.CHALLENGE, limits).isAllowed());
        QuotaResult result = store.acquire(appId, QuotaStore.Scope.CHALLENGE, limits);
        assertFalse(result.isAllowed());
        assertTrue(result.isDailyExceeded());
    }

    @Test
    void verifyShouldUseIndependentMinuteCounter() {
        String appId = "quota-verify-" + UUID.randomUUID();
        AppDefinition.QuotaLimits limits = new AppDefinition.QuotaLimits(100, 1, 100);
        assertTrue(store.acquire(appId, QuotaStore.Scope.VERIFY, limits).isAllowed());
        assertFalse(store.acquire(appId, QuotaStore.Scope.VERIFY, limits).isAllowed());
        assertTrue(store.acquire(appId, QuotaStore.Scope.CHALLENGE, limits).isAllowed());
    }
}
