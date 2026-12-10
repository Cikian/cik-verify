package cn.cikian.captcha.server.portal.service;

import cn.cikian.captcha.common.constant.CaptchaTypeConstant;
import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.config.AppDefinition;
import cn.cikian.captcha.server.config.AppRegistry;
import cn.cikian.captcha.server.portal.domain.Plan;
import cn.cikian.captcha.server.portal.repository.PlanRepository;
import cn.cikian.captcha.server.repository.AppRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * <p>
 * 套餐策略：管理端维护配置，门户创建应用与套餐变更时按策略同步
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Service
public class PlanService {

    private static final Logger log = LoggerFactory.getLogger(PlanService.class);

    private static final Pattern PLAN_CODE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{2,31}$");
    private static final Set<String> KNOWN_TYPES = Set.of(
            CaptchaTypeConstant.SLIDER, CaptchaTypeConstant.ROTATE, CaptchaTypeConstant.CONCAT,
            CaptchaTypeConstant.WORD_IMAGE_CLICK, CaptchaTypeConstant.POW);
    private static final int MAX_APPS_LIMIT = 1000;
    private static final int MAX_QUOTA = 10_000_000;
    private static final int MIN_TTL = 30;
    private static final int MAX_TTL = 3600;

    private final PlanRepository planRepository;
    private final AppRepository appRepository;
    private final AppRegistry appRegistry;

    public PlanService(PlanRepository planRepository, AppRepository appRepository,
                       AppRegistry appRegistry) {
        this.planRepository = planRepository;
        this.appRepository = appRepository;
        this.appRegistry = appRegistry;
    }

    public List<Plan> listAll() {
        return planRepository.findAll();
    }

    public List<Plan> listEnabled() {
        return planRepository.findAll().stream().filter(Plan::enabled).toList();
    }

    public Plan require(String code) {
        return planRepository.find(code)
                .orElseThrow(() -> new ApiException(ErrorCode.PLAN_UNAVAILABLE, "套餐不存在: " + code));
    }

    public Plan requireEnabled(String code) {
        Plan plan = require(code);
        if (!plan.enabled()) {
            throw new ApiException(ErrorCode.PLAN_UNAVAILABLE, "套餐已停用: " + code);
        }
        return plan;
    }

    public Plan create(PlanInput input) {
        String code = normalizeCode(input.code());
        if (planRepository.find(code).isPresent()) {
            throw ApiException.invalidParam("套餐已存在: " + code);
        }
        Plan plan = build(code, input, null, false);
        planRepository.create(plan);
        log.info("套餐创建完成 code={}", code);
        return plan;
    }

    public PlanUpdateResult update(String code, PlanInput input, boolean syncApps) {
        Plan existing = require(code);
        Plan plan = build(existing.code(), input, existing, existing.builtin());
        planRepository.update(plan);
        int syncedApps = syncApps ? syncApps(plan) : 0;
        log.info("套餐更新完成 code={} syncApps={} synced={}", code, syncApps, syncedApps);
        return new PlanUpdateResult(plan, syncedApps);
    }

    public Plan setEnabled(String code, boolean enabled) {
        Plan existing = require(code);
        if ("TRIAL".equals(existing.code()) && !enabled) {
            throw ApiException.invalidParam("内置体验版套餐不允许停用");
        }
        planRepository.setEnabled(existing.code(), enabled);
        return require(existing.code());
    }

    public void delete(String code) {
        Plan existing = require(code);
        if (existing.builtin()) {
            throw ApiException.invalidParam("内置套餐不允许删除");
        }
        if (planRepository.countUsers(existing.code()) > 0) {
            throw ApiException.invalidParam("仍有用户使用该套餐，无法删除");
        }
        if (planRepository.countApps(existing.code()) > 0) {
            throw ApiException.invalidParam("仍有应用归属该套餐，无法删除");
        }
        planRepository.delete(existing.code());
    }

    public int userCount(String planCode) {
        return planRepository.countUsers(planCode);
    }

    public int appCount(String planCode) {
        return planRepository.countApps(planCode);
    }

    /**
     * 把该套餐下所有客户自助创建的应用同步为新配置（管理端创建的应用不受影响）
     */
    public int syncApps(Plan plan) {
        int synced = 0;
        for (AppDefinition app : appRegistry.snapshot()) {
            if (app.getOwnerUserId() == null || !plan.code().equals(app.getPlanCode())) {
                continue;
            }
            applyPlan(app, plan);
            synced++;
        }
        if (synced > 0) {
            appRegistry.reload();
        }
        return synced;
    }

    /**
     * 用户套餐变更时，只同步该用户名下的自助应用
     */
    public int syncUserApps(long userId, Plan plan) {
        int synced = 0;
        for (AppDefinition app : appRegistry.snapshot()) {
            if (app.getOwnerUserId() == null || app.getOwnerUserId() != userId) {
                continue;
            }
            applyPlan(app, plan);
            synced++;
        }
        if (synced > 0) {
            appRegistry.reload();
        }
        return synced;
    }

    private void applyPlan(AppDefinition app, Plan plan) {
        String defaultType = plan.allowedTypes().contains(app.getDefaultType())
                ? app.getDefaultType() : plan.defaultType();
        appRepository.updateProvisioning(app.getAppId(), plan.allowedTypes(), defaultType,
                plan.quotas(), plan.ticketTtlSeconds(), plan.code());
    }

    private Plan build(String code, PlanInput input, Plan existing, boolean builtin) {
        String name = trim(input.name());
        if (name == null || name.isEmpty() || name.length() > 64) {
            throw ApiException.invalidParam("套餐名称长度必须为 1~64 个字符");
        }
        String description = input.description() == null ? "" : input.description().trim();
        if (description.length() > 255) {
            throw ApiException.invalidParam("套餐描述不能超过 255 个字符");
        }
        int maxApps = input.maxApps() == null
                ? existing == null ? 1 : existing.maxApps() : input.maxApps();
        if (maxApps < 1 || maxApps > MAX_APPS_LIMIT) {
            throw ApiException.invalidParam("maxApps 必须在 1~" + MAX_APPS_LIMIT + " 之间");
        }
        Set<String> types = normalizeTypes(input.allowedTypes(), existing);
        QuotaInput quotaInput = input.quotas();
        int challengePerMinute = quotaInput == null || quotaInput.challengePerMinute() == null
                ? existing == null ? 30 : existing.quotas().getChallengePerMinute()
                : quotaInput.challengePerMinute();
        int verifyPerMinute = quotaInput == null || quotaInput.verifyPerMinute() == null
                ? existing == null ? 60 : existing.quotas().getVerifyPerMinute()
                : quotaInput.verifyPerMinute();
        int challengePerDay = quotaInput == null || quotaInput.challengePerDay() == null
                ? existing == null ? 5000 : existing.quotas().getChallengePerDay()
                : quotaInput.challengePerDay();
        validateQuota("challengePerMinute", challengePerMinute);
        validateQuota("verifyPerMinute", verifyPerMinute);
        validateQuota("challengePerDay", challengePerDay);
        int ttl = input.ticketTtlSeconds() == null
                ? existing == null ? 120 : existing.ticketTtlSeconds() : input.ticketTtlSeconds();
        if (ttl < MIN_TTL || ttl > MAX_TTL) {
            throw ApiException.invalidParam("ticketTtlSeconds 必须在 " + MIN_TTL + "~" + MAX_TTL + " 之间");
        }
        boolean enabled = input.enabled() == null
                ? existing == null || existing.enabled() : input.enabled();
        if (builtin && !enabled && "TRIAL".equals(code)) {
            throw ApiException.invalidParam("内置体验版套餐不允许停用");
        }
        int sortOrder = input.sortOrder() == null
                ? existing == null ? 100 : existing.sortOrder() : input.sortOrder();
        return new Plan(code, name, description, maxApps, ttl,
                new AppDefinition.QuotaLimits(challengePerMinute, verifyPerMinute, challengePerDay),
                types, enabled, sortOrder, builtin);
    }

    private Set<String> normalizeTypes(List<String> values, Plan existing) {
        LinkedHashSet<String> types = new LinkedHashSet<>();
        if (values != null) {
            for (String value : values) {
                if (value == null || value.isBlank()) {
                    continue;
                }
                String type = value.trim().toUpperCase(Locale.ROOT);
                if (!KNOWN_TYPES.contains(type)) {
                    throw ApiException.invalidParam("不支持的验证码类型: " + value);
                }
                types.add(type);
            }
        }
        if (types.isEmpty() && existing != null) {
            types.addAll(existing.allowedTypes());
        }
        if (types.isEmpty()) {
            throw ApiException.invalidParam("allowedTypes 不能为空");
        }
        return types;
    }

    private String normalizeCode(String raw) {
        String code = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!PLAN_CODE_PATTERN.matcher(code).matches()) {
            throw ApiException.invalidParam(
                    "套餐编码必须为 3~32 位大写字母/数字/下划线，且以字母开头");
        }
        return code;
    }

    private void validateQuota(String name, int value) {
        if (value < 1 || value > MAX_QUOTA) {
            throw ApiException.invalidParam(name + " 必须在 1~" + MAX_QUOTA + " 之间");
        }
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }

    /**
     * <p>
     * 套餐可写字段
     * </p>
     */
    public record PlanInput(String code, String name, String description, Integer maxApps,
                            List<String> allowedTypes, QuotaInput quotas, Integer ticketTtlSeconds,
                            Boolean enabled, Integer sortOrder) {
    }

    public record QuotaInput(Integer challengePerMinute, Integer verifyPerMinute,
                             Integer challengePerDay) {
    }

    public record PlanUpdateResult(Plan plan, int syncedApps) {
    }
}
