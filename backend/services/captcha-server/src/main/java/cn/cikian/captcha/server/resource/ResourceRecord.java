package cn.cikian.captcha.server.resource;

import java.time.Instant;

/**
 * <p>
 * 验证码背景图资源记录（数据库行）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public record ResourceRecord(
        Long id,
        String captchaType,
        ResourceStorageType storageType,
        String location,
        String publicUrl,
        String objectKey,
        String originalName,
        String contentType,
        Long sizeBytes,
        Integer width,
        Integer height,
        String checksum,
        String tag,
        boolean enabled,
        int sortOrder,
        Instant createdAt,
        Instant updatedAt) {
}
