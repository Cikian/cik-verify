package cn.cikian.captcha.server.resource;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.config.CaptchaServerProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;

/**
 * <p>
 * 验证码服务本地磁盘资源存储
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Component
public class LocalResourceStorage {

    private final Path root;

    public LocalResourceStorage(CaptchaServerProperties properties) {
        this.root = Path.of(properties.getResourceStorage().getLocalDir())
                .toAbsolutePath().normalize();
    }

    public StoredObject save(byte[] bytes, String captchaType, String extension) {
        String typeDir = captchaType.toLowerCase(Locale.ROOT);
        Path dir = root.resolve(typeDir).normalize();
        if (!dir.startsWith(root)) {
            throw ApiException.invalidParam("非法的资源类型目录");
        }
        try {
            Files.createDirectories(dir);
            String name = UUID.randomUUID().toString().replace("-", "") + extension;
            Path target = dir.resolve(name);
            Files.write(target, bytes);
            return new StoredObject(target.toString(), null, null);
        } catch (IOException e) {
            throw ApiException.internal("保存本地资源失败");
        }
    }

    public byte[] read(String location) {
        Path path = resolveInside(location);
        try {
            return Files.readAllBytes(path);
        } catch (IOException e) {
            throw ApiException.internal("读取本地资源失败");
        }
    }

    public void delete(String location) {
        try {
            Files.deleteIfExists(resolveInside(location));
        } catch (IOException ignored) {
            // 删除失败不阻断数据库记录删除
        }
    }

    private Path resolveInside(String location) {
        Path path = Path.of(location).toAbsolutePath().normalize();
        if (!path.startsWith(root)) {
            throw ApiException.invalidParam("非法的本地资源路径");
        }
        return path;
    }
}
