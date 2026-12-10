package cn.cikian.captcha.server.resource;

import cn.cikian.captcha.common.constant.CaptchaTypeConstant;
import cn.cikian.captcha.resource.FontCache;
import cn.cikian.captcha.resource.common.model.dto.Resource;
import cn.cikian.captcha.resource.impl.LocalMemoryResourceStore;
import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.config.CaptchaServerProperties;
import cn.cikian.captcha.spring.autoconfiguration.SpringImageCaptchaProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * <p>
 * 验证码背景图管理：MySQL 记录 + 本地/OSS 文件，启动与变更后同步到内核资源库
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Service
public class CaptchaResourceService implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(CaptchaResourceService.class);

    /** 通用资源池：可被所有图片类型共用 */
    public static final String ALL = "ALL";

    /** 需要背景图的验证码类型 */
    private static final Set<String> IMAGE_TYPES = Set.of(
            CaptchaTypeConstant.SLIDER, CaptchaTypeConstant.ROTATE, CaptchaTypeConstant.CONCAT,
            CaptchaTypeConstant.WORD_IMAGE_CLICK);

    /** 管理端资源类型：图片类型 + 通用池 */
    private static final Set<String> RESOURCE_TYPES = Set.of(
            ALL, CaptchaTypeConstant.SLIDER, CaptchaTypeConstant.ROTATE,
            CaptchaTypeConstant.CONCAT, CaptchaTypeConstant.WORD_IMAGE_CLICK);

    /** 一次批量上传的最大文件数 */
    public static final int MAX_BATCH_FILES = 20;

    /** 一次批量上传的总大小上限（50MB） */
    public static final long MAX_BATCH_BYTES = 50L * 1024 * 1024;

    private final ResourceRepository resourceRepository;
    private final ResourceSettingRepository settingRepository;
    private final LocalResourceStorage localResourceStorage;
    private final OssResourceStorage ossResourceStorage;
    private final LocalMemoryResourceStore resourceStore;
    private final CaptchaServerProperties properties;
    private final SpringImageCaptchaProperties captchaProperties;
    private final ImageProcessor imageProcessor;
    private volatile String ossThumbnailSuffix = "";

    public CaptchaResourceService(ResourceRepository resourceRepository,
                                  ResourceSettingRepository settingRepository,
                                  LocalResourceStorage localResourceStorage,
                                  OssResourceStorage ossResourceStorage,
                                  LocalMemoryResourceStore resourceStore,
                                  CaptchaServerProperties properties,
                                  SpringImageCaptchaProperties captchaProperties,
                                  ImageProcessor imageProcessor) {
        this.resourceRepository = resourceRepository;
        this.settingRepository = settingRepository;
        this.localResourceStorage = localResourceStorage;
        this.ossResourceStorage = ossResourceStorage;
        this.resourceStore = resourceStore;
        this.properties = properties;
        this.captchaProperties = captchaProperties;
        this.imageProcessor = imageProcessor;
    }

    @Override
    public void afterSingletonsInstantiated() {
        reloadStore();
    }

    public List<ResourceRecord> list(String captchaType) {
        String type = normalizeType(captchaType, false);
        return resourceRepository.findAll(type);
    }

    /**
     * 当前 OSS 缩略图后缀；空字符串表示不追加。
     */
    public String ossThumbnailSuffix() {
        return ossThumbnailSuffix;
    }

    /**
     * 保存 OSS 缩略图后缀并重新加载资源池。
     */
    public String updateOssThumbnailSuffix(String rawSuffix) {
        String suffix = normalizeSuffix(rawSuffix);
        settingRepository.saveOssThumbnailSuffix(suffix);
        reloadStore();
        return ossThumbnailSuffix;
    }

    /**
     * 对 OSS 资源 publicUrl 追加缩略图后缀；LOCAL/CLASSPATH 原样返回。
     */
    public String publicUrl(ResourceRecord record) {
        String url = record.publicUrl();
        if (record.storageType() != ResourceStorageType.OSS
                || url == null || url.isBlank() || ossThumbnailSuffix.isBlank()) {
            return url;
        }
        int queryIndex = url.indexOf('?');
        if (queryIndex < 0) {
            return url + ossThumbnailSuffix;
        }
        return url.substring(0, queryIndex) + ossThumbnailSuffix + url.substring(queryIndex);
    }

    private String normalizeSuffix(String rawSuffix) {
        if (rawSuffix == null || rawSuffix.isBlank()) {
            return "";
        }
        String suffix = rawSuffix.trim();
        if (!suffix.matches("^![A-Za-z0-9_.,-]{1,64}$")) {
            throw ApiException.invalidParam("OSS 缩略图后缀必须以 ! 开头，长度 2~65，且只能包含字母、数字、_ . , -");
        }
        return suffix;
    }

    public ResourceRecord upload(MultipartFile file, String captchaType, String storageType, String tag) {
        UploadOptions options = prepareUpload(captchaType, storageType, tag);
        ResourceRecord saved = storeSingle(file, options);
        reloadStore();
        return saved;
    }

    /**
     * 批量上传：逐文件处理并返回结果，单文件失败不影响其他文件；整批只刷新一次资源池。
     * 公共参数（captchaType/storageType/tag）或整批大小/数量非法时整批返回 400。
     */
    public BatchUploadResult uploadBatch(List<MultipartFile> files, String captchaType,
                                         String storageType, String tag) {
        if (files == null || files.isEmpty()) {
            throw ApiException.invalidParam("请选择要上传的图片");
        }
        if (files.size() > MAX_BATCH_FILES) {
            throw ApiException.invalidParam("批量上传一次最多 " + MAX_BATCH_FILES + " 张图片");
        }
        long totalBytes = 0L;
        for (MultipartFile file : files) {
            totalBytes += file == null ? 0L : file.getSize();
        }
        if (totalBytes > MAX_BATCH_BYTES) {
            throw ApiException.invalidParam("批量上传总大小不能超过 50MB");
        }
        UploadOptions options = prepareUpload(captchaType, storageType, tag);
        List<BatchUploadItem> items = new ArrayList<>(files.size());
        int successCount = 0;
        for (MultipartFile file : files) {
            String fileName = file == null ? null : file.getOriginalFilename();
            try {
                items.add(BatchUploadItem.success(fileName, storeSingle(file, options)));
                successCount++;
            } catch (ApiException e) {
                items.add(BatchUploadItem.failure(fileName, e));
            } catch (RuntimeException e) {
                // 未预期异常也只影响当前文件，整批继续
                log.warn("验证码资源批量上传失败 fileName={} error={}", fileName, e.toString());
                items.add(BatchUploadItem.failure(fileName, ApiException.internal("上传失败")));
            }
        }
        if (successCount > 0) {
            reloadStore();
        }
        return new BatchUploadResult(successCount, files.size() - successCount, items);
    }

    private UploadOptions prepareUpload(String captchaType, String storageType, String tag) {
        String type = normalizeType(captchaType, false);
        if (type == null) {
            type = ALL;
        }
        ResourceStorageType storage = parseStorage(storageType);
        if (storage != ResourceStorageType.LOCAL && storage != ResourceStorageType.OSS) {
            throw ApiException.invalidParam("上传仅支持 LOCAL 或 OSS");
        }
        String tagValue = tag == null || tag.isBlank() ? "default" : tag.trim();
        if (tagValue.length() > 64) {
            throw ApiException.invalidParam("tag 长度不能超过 64");
        }
        return new UploadOptions(type, storage, tagValue);
    }

    /**
     * 处理并保存单个文件（不刷新资源池）；批量上传共用同一份公共参数
     */
    private ResourceRecord storeSingle(MultipartFile file, UploadOptions options) {
        if (file == null || file.isEmpty()) {
            throw ApiException.invalidParam("请选择要上传的图片");
        }
        if (file.getSize() > properties.getResourceStorage().getMaxUploadBytes()) {
            throw ApiException.invalidParam("图片大小超过上限");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw ApiException.invalidParam("读取上传图片失败");
        }
        // 落库前统一压缩、缩放到适合验证码展示的尺寸；本地/OSS 存处理后的内容
        ImageProcessor.ProcessedImage processed = imageProcessor.process(bytes);
        byte[] storedBytes = processed.bytes();
        StoredObject stored;
        if (options.storage() == ResourceStorageType.LOCAL) {
            stored = localResourceStorage.save(storedBytes, options.captchaType(), processed.extension());
        } else if (options.storage() == ResourceStorageType.OSS) {
            stored = ossResourceStorage.upload(storedBytes, options.captchaType(), processed.extension());
        } else {
            throw ApiException.invalidParam("上传仅支持 LOCAL 或 OSS");
        }
        ResourceRecord record = new ResourceRecord(
                null, options.captchaType(), options.storage(), stored.location(), stored.publicUrl(),
                stored.objectKey(), file.getOriginalFilename(), processed.contentType(),
                (long) storedBytes.length, processed.width(), processed.height(),
                sha256(storedBytes), options.tag(), true, 0, null, null);
        long id = resourceRepository.insert(record);
        ResourceRecord saved = resourceRepository.findById(id);
        if (saved == null) {
            throw ApiException.internal("读取已保存资源失败");
        }
        return saved;
    }

    public void setEnabled(long id, boolean enabled) {
        require(id);
        resourceRepository.updateEnabled(id, enabled);
        reloadStore();
    }

    public void delete(long id) {
        ResourceRecord record = require(id);
        resourceRepository.delete(id);
        if (record.storageType() == ResourceStorageType.LOCAL) {
            localResourceStorage.delete(record.location());
        } else if (record.storageType() == ResourceStorageType.OSS) {
            ossResourceStorage.delete(record.objectKey());
        }
        reloadStore();
    }

    /**
     * 管理端预览：仅本地/内置资源返回字节；OSS 直接使用公网地址
     */
    public ResourceContent content(long id) {
        ResourceRecord record = require(id);
        try {
            if (record.storageType() == ResourceStorageType.LOCAL) {
                return new ResourceContent(record.contentType(), localResourceStorage.read(record.location()));
            }
            if (record.storageType() == ResourceStorageType.CLASSPATH) {
                ClassPathResource resource = new ClassPathResource(record.location());
                return new ResourceContent(record.contentType(), resource.getInputStream().readAllBytes());
            }
            throw ApiException.invalidParam("OSS 资源请使用公网地址预览");
        } catch (IOException e) {
            throw ApiException.internal("读取资源内容失败");
        }
    }

    public synchronized void reloadStore() {
        String loadedSuffix = settingRepository.findOssThumbnailSuffix();
        this.ossThumbnailSuffix = loadedSuffix == null ? "" : loadedSuffix.trim();
        List<ResourceRecord> enabled = resourceRepository.findEnabled();
        resourceStore.clearAllResources();
        // clearAllResources 会同时清掉内核启动时注入的字体，这里按配置重新加入
        addConfiguredFonts();
        int added = 0;
        for (ResourceRecord record : enabled) {
            String resourceType = switch (record.storageType()) {
                case CLASSPATH -> "classpath";
                case LOCAL -> "file";
                case OSS -> "url";
            };
            String data = record.storageType() == ResourceStorageType.OSS
                    ? publicUrl(record) : record.location();
            if (data == null || data.isBlank()) {
                log.warn("验证码资源缺少位置信息，已跳过: id={}", record.id());
                continue;
            }
            // ALL 是通用池：同步注入到所有图片类型的资源池
            if (ALL.equals(record.captchaType())) {
                for (String type : IMAGE_TYPES) {
                    resourceStore.addResource(type, new Resource(resourceType, data, record.tag()));
                    added++;
                }
            } else {
                resourceStore.addResource(record.captchaType(), new Resource(resourceType, data, record.tag()));
                added++;
            }
        }
        log.info("验证码资源同步完成，启用资源数={}，已加入内核={}", enabled.size(), added);
        for (String type : IMAGE_TYPES) {
            if (resourceStore.listResourcesByTypeAndTag(type, null).isEmpty()) {
                log.warn("验证码类型 {} 暂无可用背景图，请在管理端上传资源", type);
            }
        }
    }

    private ResourceRecord require(long id) {
        ResourceRecord record = resourceRepository.findById(id);
        if (record == null) {
            throw ApiException.invalidParam("资源不存在: " + id);
        }
        return record;
    }

    private void addConfiguredFonts() {
        List<String> fontPaths = captchaProperties.getFontPath();
        if (fontPaths == null || fontPaths.isEmpty()) {
            return;
        }
        for (String fontPath : fontPaths) {
            if (fontPath == null || fontPath.isBlank()) {
                continue;
            }
            int index = fontPath.indexOf(':');
            String type = index > 0 ? fontPath.substring(0, index) : "";
            String path = index > 0 ? fontPath.substring(index + 1) : fontPath;
            resourceStore.addResource(FontCache.FONT_TYPE, new Resource(type, path));
        }
    }

    private String normalizeType(String captchaType, boolean require) {
        if (captchaType == null || captchaType.isBlank()) {
            if (require) {
                throw ApiException.invalidParam("captchaType 不能为空");
            }
            return null;
        }
        String type = captchaType.trim().toUpperCase(Locale.ROOT);
        if (!RESOURCE_TYPES.contains(type)) {
            throw ApiException.invalidParam("不支持的验证码类型: " + captchaType);
        }
        return type;
    }

    private ResourceStorageType parseStorage(String storageType) {
        if (storageType == null || storageType.isBlank()) {
            return ResourceStorageType.LOCAL;
        }
        try {
            return ResourceStorageType.valueOf(storageType.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.invalidParam("storageType 只能是 LOCAL 或 OSS");
        }
    }

    private String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw ApiException.internal("计算文件校验失败");
        }
    }

    /**
     * <p>
     * 管理端预览内容
     * </p>
     */
    public record ResourceContent(String contentType, byte[] bytes) {
    }

    /**
     * <p>
     * 单文件上传的公共参数（整批共用）
     * </p>
     */
    private record UploadOptions(String captchaType, ResourceStorageType storage, String tag) {
    }

    /**
     * <p>
     * 批量上传结果：严格保持提交顺序
     * </p>
     */
    public record BatchUploadResult(int successCount, int failureCount,
                                    List<BatchUploadItem> items) {
    }

    /**
     * <p>
     * 单个文件的处理结果：成功时 resource 非空，失败时 error 非空
     * </p>
     */
    public record BatchUploadItem(String fileName, ResourceRecord resource, ApiException error) {

        static BatchUploadItem success(String fileName, ResourceRecord resource) {
            return new BatchUploadItem(fileName, resource, null);
        }

        static BatchUploadItem failure(String fileName, ApiException error) {
            return new BatchUploadItem(fileName, null, error);
        }

        public boolean success() {
            return error == null;
        }
    }
}
