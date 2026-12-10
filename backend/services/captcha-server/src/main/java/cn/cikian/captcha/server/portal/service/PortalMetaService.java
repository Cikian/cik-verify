package cn.cikian.captcha.server.portal.service;

import cn.cikian.captcha.server.portal.common.PortalCaptchaTypes;
import cn.cikian.captcha.server.portal.config.PortalProperties;
import cn.cikian.captcha.server.portal.domain.Plan;
import cn.cikian.captcha.server.portal.domain.PortalUser;
import cn.cikian.captcha.server.portal.domain.PortalViews;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * <p>
 * 门户公开信息：服务信息、验证码类型与启用中套餐（只暴露契约允许的公开字段）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Service
public class PortalMetaService {

    private static final String SERVICE_NAME = "CikVerify";
    private static final String SERVICE_VERSION = "1.0.0";
    private static final String DOCS_PATH = "/console/docs";

    private final PlanService planService;
    private final PortalProperties properties;

    public PortalMetaService(PlanService planService, PortalProperties properties) {
        this.planService = planService;
        this.properties = properties;
    }

    public PortalViews.Meta meta(Optional<PortalUser> viewer) {
        String currentPlan = viewer.map(PortalUser::planCode).orElse(null);
        List<PortalViews.PlanPublic> plans = planService.listEnabled().stream()
                .sorted(Comparator.comparingInt(Plan::sortOrder).thenComparing(Plan::code))
                .map(plan -> new PortalViews.PlanPublic(
                        plan.code(),
                        plan.name(),
                        plan.description(),
                        plan.maxApps(),
                        PortalCaptchaTypes.canonicalOrder(plan.allowedTypes()),
                        PortalViews.Quota.from(plan.quotas()),
                        plan.ticketTtlSeconds(),
                        currentPlan != null && currentPlan.equalsIgnoreCase(plan.code())))
                .toList();
        List<PortalViews.CaptchaType> types = PortalCaptchaTypes.all().stream()
                .map(type -> new PortalViews.CaptchaType(type.type(), type.name(), type.description()))
                .toList();
        PortalViews.ServiceInfo service = new PortalViews.ServiceInfo(SERVICE_NAME, SERVICE_VERSION,
                properties.getSupportEmail(), DOCS_PATH);
        return new PortalViews.Meta(service, types, plans);
    }
}
