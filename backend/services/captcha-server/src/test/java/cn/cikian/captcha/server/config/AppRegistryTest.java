package cn.cikian.captcha.server.config;

import cn.cikian.captcha.server.repository.AppRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 应用注册表测试：MySQL 仓储抽象下的校验、重载与启停
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
class AppRegistryTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    void shouldLoadFromRepository() {
        FakeAppRepository repository = new FakeAppRepository();
        repository.apps.add(app("test-app", true, Set.of("SLIDER"), "SLIDER", SECRET));
        AppRegistry registry = newRegistry(repository);
        assertEquals(1, registry.size());
        AppDefinition app = registry.find("test-app").orElseThrow();
        assertTrue(app.isEnabled());
        assertEquals(SECRET, app.getAppSecret());
        assertEquals("SLIDER", app.getDefaultType());
    }

    @Test
    void shouldRejectDuplicateAppId() {
        FakeAppRepository repository = new FakeAppRepository();
        repository.apps.add(app("dup-app", true, Set.of("SLIDER"), "SLIDER", SECRET));
        repository.apps.add(app("dup-app", true, Set.of("SLIDER"), "SLIDER", SECRET));
        assertThrows(IllegalStateException.class, () -> newRegistry(repository));
    }

    @Test
    void shouldRejectWeakSecret() {
        FakeAppRepository repository = new FakeAppRepository();
        repository.apps.add(app("weak-app", true, Set.of("SLIDER"), "SLIDER", "short"));
        assertThrows(IllegalStateException.class, () -> newRegistry(repository));
    }

    @Test
    void shouldRejectInvalidDefaultType() {
        FakeAppRepository repository = new FakeAppRepository();
        repository.apps.add(app("bad-type-app", true, Set.of("SLIDER"), "ROTATE", SECRET));
        assertThrows(IllegalStateException.class, () -> newRegistry(repository));
    }

    @Test
    void shouldRejectInvalidAllowedIp() {
        FakeAppRepository repository = new FakeAppRepository();
        AppDefinition base = app("bad-ip-app", true, Set.of("SLIDER"), "SLIDER", SECRET);
        repository.apps.add(new AppDefinition(base.getAppId(), true, base.getAllowedTypes(),
                base.getDefaultType(), base.getQuotas(), List.of("not-a-cidr"),
                base.getTicketTtlSeconds(), base.getAppSecret(), null, null));
        assertThrows(IllegalStateException.class, () -> newRegistry(repository));
    }

    @Test
    void reloadShouldReplaceSnapshot() {
        FakeAppRepository repository = new FakeAppRepository();
        repository.apps.add(app("reload-app", true, Set.of("SLIDER"), "SLIDER", SECRET));
        AppRegistry registry = newRegistry(repository);
        assertTrue(registry.find("reload-app").orElseThrow().isEnabled());

        repository.apps.clear();
        repository.apps.add(app("reload-app", false, Set.of("SLIDER"), "SLIDER", SECRET));
        assertEquals(1, registry.reload());
        assertFalse(registry.find("reload-app").orElseThrow().isEnabled());
    }

    @Test
    void setEnabledShouldUpdateRepositoryAndMemory() {
        FakeAppRepository repository = new FakeAppRepository();
        repository.apps.add(app("state-app", true, Set.of("SLIDER"), "SLIDER", SECRET));
        AppRegistry registry = newRegistry(repository);
        assertTrue(registry.setEnabled("state-app", false));
        assertFalse(registry.find("state-app").orElseThrow().isEnabled());
        assertFalse(repository.apps.get(0).isEnabled());
    }

    private AppRegistry newRegistry(AppRepository repository) {
        AppRegistry registry = new AppRegistry(new CaptchaServerProperties(), repository);
        registry.init();
        return registry;
    }

    private AppDefinition app(String appId, boolean enabled, Set<String> types, String defaultType,
                              String secret) {
        return new AppDefinition(appId, enabled, new LinkedHashSet<>(types), defaultType,
                new AppDefinition.QuotaLimits(60, 120, 20000), List.of(),
                120, secret, null, null);
    }

    private static final class FakeAppRepository implements AppRepository {
        private final List<AppDefinition> apps = new ArrayList<>();

        @Override
        public List<AppDefinition> loadAll() {
            return List.copyOf(apps);
        }

        @Override
        public void create(AppDefinition app) {
            apps.add(app);
        }

        @Override
        public void update(AppDefinition app) {
            for (int i = 0; i < apps.size(); i++) {
                if (apps.get(i).getAppId().equals(app.getAppId())) {
                    apps.set(i, app);
                    return;
                }
            }
        }

        @Override
        public void delete(String appId) {
            apps.removeIf(app -> app.getAppId().equals(appId));
        }

        @Override
        public void updateEnabled(String appId, boolean enabled) {
            for (int i = 0; i < apps.size(); i++) {
                if (apps.get(i).getAppId().equals(appId)) {
                    apps.set(i, apps.get(i).withEnabled(enabled));
                    return;
                }
            }
        }

        @Override
        public void rotateSecret(String appId, String newSecret, Instant previousSecretExpiresAt) {
            for (int i = 0; i < apps.size(); i++) {
                AppDefinition app = apps.get(i);
                if (app.getAppId().equals(appId)) {
                    apps.set(i, new AppDefinition(app.getAppId(), app.isEnabled(), app.getAllowedTypes(),
                            app.getDefaultType(), app.getQuotas(), app.getAllowedIps(),
                            app.getTicketTtlSeconds(), newSecret, app.getAppSecret(),
                            previousSecretExpiresAt, app.getAppName(), app.getOwnerUserId(),
                            app.getOwnerEmail(), app.getPlanCode()));
                    return;
                }
            }
        }

        @Override
        public void updateProvisioning(String appId, Set<String> allowedTypes, String defaultType,
                                       AppDefinition.QuotaLimits quotas, int ticketTtlSeconds,
                                       String planCode) {
            for (int i = 0; i < apps.size(); i++) {
                AppDefinition app = apps.get(i);
                if (app.getAppId().equals(appId)) {
                    apps.set(i, new AppDefinition(app.getAppId(), app.isEnabled(), allowedTypes,
                            defaultType, quotas, app.getAllowedIps(), ticketTtlSeconds,
                            app.getAppSecret(), app.getPreviousSecret(),
                            app.getPreviousSecretExpiresAt(), app.getAppName(),
                            app.getOwnerUserId(), app.getOwnerEmail(), planCode));
                    return;
                }
            }
        }
    }
}
