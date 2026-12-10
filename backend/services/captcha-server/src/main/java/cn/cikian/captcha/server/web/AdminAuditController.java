package cn.cikian.captcha.server.web;

import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.portal.domain.AuditEntry;
import cn.cikian.captcha.server.portal.domain.PageResult;
import cn.cikian.captcha.server.portal.service.AuditAction;
import cn.cikian.captcha.server.portal.service.AuditService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

/**
 * <p>
 * 管理面操作审计接口：按动作/关键字/日期检索，按时间倒序分页
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@RestController
@RequestMapping("/admin/v1/audit")
public class AdminAuditController {

    /** 审计查询允许的最大日期跨度（天） */
    private static final long MAX_RANGE_DAYS = 90;

    private final AuditService auditService;
    private final Clock clock;

    public AdminAuditController(AuditService auditService, Clock clock) {
        this.auditService = auditService;
        this.clock = clock;
    }

    @GetMapping
    public ApiResponse<PageResult<AdminAuditViews.AuditItem>> search(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        LocalDate fromDate = parseDate(from);
        LocalDate toDate = parseDate(to);
        if (fromDate != null && toDate != null) {
            if (toDate.isBefore(fromDate)) {
                throw ApiException.invalidParam("to 不能早于 from");
            }
            if (ChronoUnit.DAYS.between(fromDate, toDate) > MAX_RANGE_DAYS) {
                throw ApiException.invalidParam("审计查询时间跨度不能超过 " + MAX_RANGE_DAYS + " 天");
            }
        }
        Instant fromInstant = fromDate == null ? null : fromDate.atStartOfDay(clock.getZone()).toInstant();
        Instant toInstant = toDate == null ? null
                : toDate.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        String normalizedAction = action == null || action.isBlank()
                ? null : action.trim().toUpperCase(Locale.ROOT);
        PageResult<AuditEntry> result = auditService.search(normalizedAction, keyword,
                fromInstant, toInstant, page, size);
        List<AdminAuditViews.AuditItem> items = result.items().stream()
                .map(entry -> new AdminAuditViews.AuditItem(entry.id(), entry.email(), entry.actor(),
                        entry.action(), AuditAction.labelOf(entry.action()), entry.target(),
                        entry.ip(), entry.detail(),
                        AdminTime.format(entry.createdAt(), clock)))
                .toList();
        return ApiResponse.ofSuccess(new PageResult<>(items, result.page(), result.size(),
                result.total()));
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw ApiException.invalidParam("日期格式必须为 yyyy-MM-dd");
        }
    }
}
