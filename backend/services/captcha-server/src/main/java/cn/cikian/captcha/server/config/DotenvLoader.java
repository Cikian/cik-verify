package cn.cikian.captcha.server.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * <p>
 * 本地开发用 .env 加载器：在 Spring 启动前把 KEY=VALUE 写入系统属性。
 * 已存在的环境变量优先，不会被 .env 覆盖；不打印任何值。
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public final class DotenvLoader {

    private DotenvLoader() {
    }

    public static void load(String[] args) {
        if (isProduction(args)) {
            // 生产环境不使用 .env，避免误加载本地开发配置（尤其是管理端 Token）
            return;
        }
        Path file = findFile();
        if (file == null) {
            return;
        }
        int loaded = 0;
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if (line.startsWith("export ")) {
                    line = line.substring("export ".length()).trim();
                }
                int index = line.indexOf('=');
                if (index <= 0) {
                    continue;
                }
                String key = line.substring(0, index).trim();
                String value = line.substring(index + 1).trim();
                if (value.length() >= 2
                        && ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'")))) {
                    value = value.substring(1, value.length() - 1);
                }
                if (key.isEmpty() || System.getenv(key) != null || System.getProperty(key) != null) {
                    continue;
                }
                System.setProperty(key, value);
                loaded++;
            }
            System.out.println("[captcha] loaded .env: " + file.toAbsolutePath() + " (" + loaded + " vars)");
        } catch (IOException e) {
            System.out.println("[captcha] failed to read .env: " + file.toAbsolutePath());
        }
    }

    private static boolean isProduction(String[] args) {
        String env = System.getenv("SPRING_PROFILES_ACTIVE");
        if (env != null && env.toLowerCase(java.util.Locale.ROOT).contains("prod")) {
            return true;
        }
        if (args != null) {
            for (String arg : args) {
                if (arg == null) {
                    continue;
                }
                String lower = arg.toLowerCase(java.util.Locale.ROOT);
                if (lower.contains("spring.profiles.active") && lower.contains("prod")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Path findFile() {
        String explicit = System.getenv("CAPTCHA_ENV_FILE");
        if (explicit != null && !explicit.isBlank()) {
            Path path = Path.of(explicit.trim());
            if (Files.isRegularFile(path)) {
                return path;
            }
        }
        // 依次尝试：模块目录、backend/ 目录、仓库根目录（本地开发常用启动位置）
        for (String candidate : List.of(
                ".env",
                "config/.env",
                "services/captcha-server/.env",
                "backend/services/captcha-server/.env")) {
            Path path = Path.of(candidate);
            if (Files.isRegularFile(path)) {
                return path;
            }
        }
        return null;
    }
}
