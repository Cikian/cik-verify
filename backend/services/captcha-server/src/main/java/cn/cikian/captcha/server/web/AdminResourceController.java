package cn.cikian.captcha.server.web;

import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ClientIpResolver;
import cn.cikian.captcha.server.portal.service.AuditAction;
import cn.cikian.captcha.server.portal.service.AuditService;
import cn.cikian.captcha.server.resource.CaptchaResourceService;
import cn.cikian.captcha.server.resource.ResourceRecord;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * <p>
 * 管理面资源管理：上传、批量上传、列表、启停、删除、预览；图片统一由验证码服务保存
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@RestController
@RequestMapping("/admin/v1/resources")
public class AdminResourceController {

    private final CaptchaResourceService resourceService;
    private final AuditService auditService;
    private final ClientIpResolver clientIpResolver;

    public AdminResourceController(CaptchaResourceService resourceService, AuditService auditService,
                                   ClientIpResolver clientIpResolver) {
        this.resourceService = resourceService;
        this.auditService = auditService;
        this.clientIpResolver = clientIpResolver;
    }

    @GetMapping
    public ApiResponse<List<AdminViews.Resource>> list(
            @RequestParam(required = false) String captchaType) {
        List<AdminViews.Resource> resources = resourceService.list(captchaType).stream()
                .map(this::toView)
                .toList();
        return ApiResponse.ofSuccess(resources);
    }

    @GetMapping("/settings")
    public ApiResponse<AdminViews.ResourceSettings> settings() {
        return ApiResponse.ofSuccess(new AdminViews.ResourceSettings(
                resourceService.ossThumbnailSuffix()));
    }

    @PutMapping("/settings")
    public ApiResponse<AdminViews.ResourceSettings> updateSettings(
            @RequestBody ResourceSettingsRequest request, HttpServletRequest httpRequest) {
        String suffix = resourceService.updateOssThumbnailSuffix(
                request == null ? null : request.ossThumbnailSuffix());
        auditService.recordAdmin(null, AuditAction.RESOURCE_SETTINGS_UPDATE, "resources/settings",
                "ossThumbnailSuffix=" + suffix, clientIp(httpRequest));
        return ApiResponse.ofSuccess(new AdminViews.ResourceSettings(suffix));
    }

    @PostMapping
    public ApiResponse<AdminViews.Resource> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "captchaType", required = false) String captchaType,
            @RequestParam(value = "storageType", defaultValue = "LOCAL") String storageType,
            @RequestParam(value = "tag", defaultValue = "default") String tag,
            HttpServletRequest httpRequest) {
        ResourceRecord saved = resourceService.upload(file, captchaType, storageType, tag);
        auditService.recordAdmin(null, AuditAction.RESOURCE_UPLOAD, String.valueOf(saved.id()),
                saved.originalName(), clientIp(httpRequest));
        return ApiResponse.ofSuccess(toView(saved));
    }

    /**
     * 批量上传：逐文件返回结果，单个失败不影响其他文件；整批结束后只刷新一次资源池
     */
    @PostMapping("/batch")
    public ApiResponse<AdminResourceViews.BatchResult> uploadBatch(
            @RequestParam(value = "files", required = false) List<MultipartFile> files,
            @RequestParam(value = "captchaType", required = false) String captchaType,
            @RequestParam(value = "storageType", defaultValue = "LOCAL") String storageType,
            @RequestParam(value = "tag", defaultValue = "default") String tag,
            HttpServletRequest httpRequest) {
        CaptchaResourceService.BatchUploadResult result = resourceService.uploadBatch(
                files, captchaType, storageType, tag);
        List<AdminResourceViews.BatchItem> items = result.items().stream()
                .map(item -> item.success()
                        ? new AdminResourceViews.BatchItem(item.fileName(), true,
                        toView(item.resource()), null)
                        : new AdminResourceViews.BatchItem(item.fileName(), false, null,
                        new AdminResourceViews.BatchError(
                                item.error().getErrorCode().getCode(), item.error().getMessage())))
                .toList();
        auditService.recordAdmin(null, AuditAction.RESOURCE_BATCH_UPLOAD, "resources/batch",
                "成功 " + result.successCount() + " 张，失败 " + result.failureCount() + " 张",
                clientIp(httpRequest));
        return ApiResponse.ofSuccess(new AdminResourceViews.BatchResult(
                result.successCount(), result.failureCount(), items));
    }

    @PostMapping("/{id}/enable")
    public ApiResponse<AdminViews.Resource> enable(@PathVariable long id,
                                                   HttpServletRequest request) {
        return toggle(id, true, request);
    }

    @PostMapping("/{id}/disable")
    public ApiResponse<AdminViews.Resource> disable(@PathVariable long id,
                                                    HttpServletRequest request) {
        return toggle(id, false, request);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Boolean> delete(@PathVariable long id, HttpServletRequest request) {
        resourceService.delete(id);
        auditService.recordAdmin(null, AuditAction.RESOURCE_DELETE, String.valueOf(id), null,
                clientIp(request));
        return ApiResponse.ofSuccess(true);
    }

    @GetMapping("/{id}/content")
    public ResponseEntity<byte[]> content(@PathVariable long id) {
        CaptchaResourceService.ResourceContent content = resourceService.content(id);
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(content.contentType() == null
                    ? MediaType.APPLICATION_OCTET_STREAM_VALUE : content.contentType());
        } catch (RuntimeException e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.noStore())
                .body(content.bytes());
    }

    private ApiResponse<AdminViews.Resource> toggle(long id, boolean enabled,
                                                    HttpServletRequest request) {
        resourceService.setEnabled(id, enabled);
        auditService.recordAdmin(null, enabled ? AuditAction.RESOURCE_ENABLE : AuditAction.RESOURCE_DISABLE,
                String.valueOf(id), null, clientIp(request));
        AdminViews.Resource resource = resourceService.list(null).stream()
                .filter(item -> item.id() == id)
                .findFirst()
                .map(this::toView)
                .orElseThrow(() -> ApiException.invalidParam("资源不存在: " + id));
        return ApiResponse.ofSuccess(resource);
    }

    private String clientIp(HttpServletRequest request) {
        return AdminClientIp.resolve(request, clientIpResolver);
    }

    private AdminViews.Resource toView(ResourceRecord record) {
        return new AdminViews.Resource(
                record.id(), record.captchaType(), record.storageType().name(),
                record.originalName(), record.contentType(),
                record.sizeBytes() == null ? 0 : record.sizeBytes(),
                record.width(), record.height(), record.tag(), record.enabled(),
                resourceService.publicUrl(record),
                record.createdAt() == null ? null : record.createdAt().toString());
    }

    public record ResourceSettingsRequest(String ossThumbnailSuffix) {
    }
}
