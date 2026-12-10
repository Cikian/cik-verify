package cn.cikian.captcha.server.portal.service;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.portal.common.PortalApiException;
import cn.cikian.captcha.server.portal.common.PortalCaptchaTypes;
import cn.cikian.captcha.server.portal.common.PortalRequestContext;
import cn.cikian.captcha.server.portal.common.PortalTime;
import cn.cikian.captcha.server.portal.common.PortalValidators;
import cn.cikian.captcha.server.portal.config.PortalProperties;
import cn.cikian.captcha.server.portal.domain.Plan;
import cn.cikian.captcha.server.portal.domain.PortalUser;
import cn.cikian.captcha.server.portal.domain.PortalViews;
import cn.cikian.captcha.server.portal.domain.SessionRecord;
import cn.cikian.captcha.server.portal.repository.PortalAppRepository;
import cn.cikian.captcha.server.portal.repository.SessionRepository;
import cn.cikian.captcha.server.portal.repository.UserRepository;
import cn.cikian.captcha.server.portal.security.PortalPasswordHasher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * <p>
 * 门户认证：注册/登录/登出/改密/重置密码与登录风控（连续失败计数、验证码要求、临时锁定）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Service
public class PortalAuthService {

    private static final Logger log = LoggerFactory.getLogger(PortalAuthService.class);

    private final UserRepository userRepository;
    private final SessionRepository sessionRepository;
    private final PortalAppRepository appRepository;
    private final PlanService planService;
    private final PortalPasswordHasher passwordHasher;
    private final PortalSessionService sessionService;
    private final PortalEmailCodeService emailCodeService;
    private final PortalCaptchaService captchaService;
    private final AuditService auditService;
    private final PortalProperties properties;
    private final Clock clock;
    /** 账号不存在时也执行一次同等代价的哈希校验，避免通过响应时间枚举邮箱 */
    private final String dummyPasswordHash;

    public PortalAuthService(UserRepository userRepository, SessionRepository sessionRepository,
                             PortalAppRepository appRepository, PlanService planService,
                             PortalPasswordHasher passwordHasher, PortalSessionService sessionService,
                             PortalEmailCodeService emailCodeService,
                             PortalCaptchaService captchaService, AuditService auditService,
                             PortalProperties properties, Clock clock) {
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.appRepository = appRepository;
        this.planService = planService;
        this.passwordHasher = passwordHasher;
        this.sessionService = sessionService;
        this.emailCodeService = emailCodeService;
        this.captchaService = captchaService;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
        this.dummyPasswordHash = passwordHasher.hash(UUID.randomUUID().toString());
    }

    /**
     * 注册：验证码校验 → 默认套餐校验 → 创建账号 → 建会话 → 审计
     */
    public PortalViews.AuthResult register(String email, String code, String password, String nickname,
                                           HttpServletRequest request, HttpServletResponse response) {
        if (!properties.isRegistrationEnabled()) {
            throw new ApiException(ErrorCode.PORTAL_FORBIDDEN, "注册暂未开放");
        }
        String normalizedEmail = PortalValidators.requireEmail(email);
        PortalValidators.validatePassword(password);
        String normalizedNickname = PortalValidators.normalizeNickname(nickname);

        if (userRepository.findByEmail(normalizedEmail).isPresent()) {
            throw new ApiException(ErrorCode.EMAIL_ALREADY_REGISTERED,
                    ErrorCode.EMAIL_ALREADY_REGISTERED.getDefaultMessage());
        }
        emailCodeService.verify(normalizedEmail, PortalEmailCodeService.PURPOSE_REGISTER, code);
        Plan plan = planService.requireEnabled(properties.getDefaultPlanCode());

        Instant now = clock.instant();
        long userId;
        try {
            userId = userRepository.create(normalizedEmail, passwordHasher.hash(password),
                    normalizedNickname, plan.code(), now);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(ErrorCode.EMAIL_ALREADY_REGISTERED,
                    ErrorCode.EMAIL_ALREADY_REGISTERED.getDefaultMessage());
        }
        PortalUser user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.internal("创建账号失败"));

        String ip = PortalRequestContext.clientIp(request);
        PortalSessionService.IssuedSession session =
                sessionService.issue(userId, ip, request.getHeader("User-Agent"));
        sessionService.writeSessionCookie(response, session.token());
        auditService.recordUser(userId, normalizedEmail, AuditAction.USER_REGISTER,
                normalizedEmail, "plan=" + plan.code(), ip);
        log.info("portal_user_registered userId={} clientIp={}", userId, ip);
        return new PortalViews.AuthResult(userBrief(user, plan), format(session.expiresAt()));
    }

    /**
     * 登录：账号不存在/密码错误统一 4101；连续失败触发人机验证与锁定
     */
    public PortalViews.AuthResult login(String email, String password, String captchaTicket,
                                        HttpServletRequest request, HttpServletResponse response) {
        String ip = PortalRequestContext.clientIp(request);
        Instant now = clock.instant();
        String normalizedEmail = PortalValidators.normalizeEmailOrNull(email);
        if (normalizedEmail == null) {
            passwordHasher.matches(password == null ? "" : password, dummyPasswordHash);
            auditService.recordAnonymous(truncate(email), AuditAction.USER_LOGIN_FAILED,
                    truncate(email), "invalid-email", ip);
            throw new ApiException(ErrorCode.LOGIN_FAILED, ErrorCode.LOGIN_FAILED.getDefaultMessage());
        }

        PortalUser user = userRepository.findByEmail(normalizedEmail).orElse(null);
        if (user == null) {
            passwordHasher.matches(password == null ? "" : password, dummyPasswordHash);
            auditService.recordAnonymous(normalizedEmail, AuditAction.USER_LOGIN_FAILED,
                    normalizedEmail, "unknown-account", ip);
            throw new ApiException(ErrorCode.LOGIN_FAILED, ErrorCode.LOGIN_FAILED.getDefaultMessage());
        }
        if (!user.isActive()) {
            auditService.recordUser(user.id(), user.email(), AuditAction.USER_LOGIN_FAILED,
                    user.email(), "account-disabled", ip);
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED,
                    ErrorCode.ACCOUNT_DISABLED.getDefaultMessage());
        }
        if (user.isLocked(now)) {
            auditService.recordUser(user.id(), user.email(), AuditAction.USER_LOGIN_FAILED,
                    user.email(), "account-locked", ip);
            throw PortalApiException.accountLocked(remainingMinutes(user.lockedUntil(), now));
        }

        int failures = effectiveFailures(user, now);
        if (failures >= Math.max(1, properties.getLoginCaptchaAfterFailures())) {
            if (captchaTicket == null || captchaTicket.isBlank()) {
                throw PortalApiException.captchaRequired();
            }
            captchaService.require(request, captchaTicket);
        }

        if (!passwordHasher.matches(password == null ? "" : password, user.passwordHash())) {
            throw recordLoginFailure(user, now, ip);
        }

        userRepository.updateLoginSuccess(user.id(), now, ip);
        PortalSessionService.IssuedSession session =
                sessionService.issue(user.id(), ip, request.getHeader("User-Agent"));
        sessionService.writeSessionCookie(response, session.token());
        auditService.recordUser(user.id(), user.email(), AuditAction.USER_LOGIN,
                user.email(), null, ip);
        return new PortalViews.AuthResult(userBrief(user, currentPlan(user)),
                format(session.expiresAt()));
    }

    public PortalViews.Me me(PortalUser user, SessionRecord session) {
        PortalUser latest = userRepository.findById(user.id()).orElse(user);
        Plan plan = currentPlan(latest);
        int appCount = appRepository.countByOwner(latest.id());
        return new PortalViews.Me(profile(latest, plan), appCount, format(session.expiresAt()));
    }

    public void logout(PortalUser user, String tokenHash, HttpServletRequest request,
                       HttpServletResponse response) {
        String ip = PortalRequestContext.clientIp(request);
        sessionService.revoke(tokenHash);
        sessionService.clearSessionCookie(response);
        if (user != null) {
            auditService.recordUser(user.id(), user.email(), AuditAction.USER_LOGOUT,
                    user.email(), null, ip);
        }
    }

    public void logoutAll(PortalUser user, String tokenHash, HttpServletRequest request,
                          HttpServletResponse response) {
        String ip = PortalRequestContext.clientIp(request);
        sessionService.revokeAll(user.id());
        sessionService.clearSessionCookie(response);
        auditService.recordUser(user.id(), user.email(), AuditAction.USER_LOGOUT_ALL,
                user.email(), null, ip);
    }

    /**
     * 修改密码：校验当前密码，成功后仅保留当前会话
     */
    public void changePassword(PortalUser user, String tokenHash, String currentPassword,
                               String newPassword, HttpServletRequest request) {
        String ip = PortalRequestContext.clientIp(request);
        if (!passwordHasher.matches(currentPassword == null ? "" : currentPassword, user.passwordHash())) {
            auditService.recordUser(user.id(), user.email(), AuditAction.USER_PASSWORD_CHANGE_FAILED,
                    user.email(), "wrong-current-password", ip);
            throw new ApiException(ErrorCode.LOGIN_FAILED, "当前密码错误");
        }
        PortalValidators.validatePassword(newPassword);
        userRepository.updatePassword(user.id(), passwordHasher.hash(newPassword));
        sessionService.revokeOthers(user.id(), tokenHash);
        auditService.recordUser(user.id(), user.email(), AuditAction.USER_PASSWORD_CHANGE,
                user.email(), null, ip);
        log.info("portal_password_changed userId={} clientIp={}", user.id(), ip);
    }

    /**
     * 忘记密码重置：校验 RESET_PASSWORD 验证码后更新密码、清空全部会话
     */
    public void resetPassword(String email, String code, String newPassword,
                              HttpServletRequest request) {
        String normalizedEmail = PortalValidators.requireEmail(email);
        PortalValidators.validatePassword(newPassword);
        emailCodeService.verify(normalizedEmail, PortalEmailCodeService.PURPOSE_RESET_PASSWORD, code);
        PortalUser user = userRepository.findByEmail(normalizedEmail).orElseThrow(() ->
                new ApiException(ErrorCode.EMAIL_CODE_INVALID,
                        ErrorCode.EMAIL_CODE_INVALID.getDefaultMessage()));
        String ip = PortalRequestContext.clientIp(request);
        userRepository.updatePassword(user.id(), passwordHasher.hash(newPassword));
        sessionRepository.deleteByUser(user.id());
        auditService.recordUser(user.id(), user.email(), AuditAction.USER_PASSWORD_RESET,
                user.email(), null, ip);
        log.info("portal_password_reset userId={} clientIp={}", user.id(), ip);
    }

    private ApiException recordLoginFailure(PortalUser user, Instant now, String ip) {
        int nextFailures = effectiveFailures(user, now) + 1;
        int maxFailures = Math.max(2, properties.getLoginMaxFailures());
        if (nextFailures >= maxFailures) {
            Instant lockedUntil = now.plus(Duration.ofMinutes(Math.max(1, properties.getLoginLockMinutes())));
            userRepository.updateSecurity(user.id(), nextFailures, lockedUntil);
            auditService.recordUser(user.id(), user.email(), AuditAction.USER_LOGIN_FAILED,
                    user.email(), "locked", ip);
            return PortalApiException.accountLocked(remainingMinutes(lockedUntil, now));
        }
        userRepository.updateSecurity(user.id(), nextFailures, null);
        auditService.recordUser(user.id(), user.email(), AuditAction.USER_LOGIN_FAILED,
                user.email(), "failed=" + nextFailures, ip);
        return new ApiException(ErrorCode.LOGIN_FAILED, ErrorCode.LOGIN_FAILED.getDefaultMessage());
    }

    private int effectiveFailures(PortalUser user, Instant now) {
        if (user.lockedUntil() != null && !user.lockedUntil().isAfter(now)) {
            return 0;
        }
        return Math.max(0, user.failedLoginCount());
    }

    private long remainingMinutes(Instant lockedUntil, Instant now) {
        if (lockedUntil == null) {
            return 1;
        }
        long seconds = Math.max(1, Duration.between(now, lockedUntil).getSeconds());
        return (seconds + 59) / 60;
    }

    private Plan currentPlan(PortalUser user) {
        return planService.require(user.planCode());
    }

    private PortalViews.UserBrief userBrief(PortalUser user, Plan plan) {
        return new PortalViews.UserBrief(user.id(), user.email(), user.nickname(),
                new PortalViews.PlanRef(plan.code(), plan.name()), format(user.createdAt()));
    }

    private PortalViews.UserProfile profile(PortalUser user, Plan plan) {
        PortalViews.PlanSummary planSummary = new PortalViews.PlanSummary(plan.code(), plan.name(),
                plan.description(), plan.maxApps(), PortalCaptchaTypes.canonicalOrder(plan.allowedTypes()),
                PortalViews.Quota.from(plan.quotas()), plan.ticketTtlSeconds());
        return new PortalViews.UserProfile(user.id(), user.email(), user.nickname(), planSummary,
                format(user.createdAt()), format(user.lastLoginAt()), user.emailVerifiedAt() != null);
    }

    private String format(Instant instant) {
        return PortalTime.iso(instant, clock.getZone());
    }

    private static String truncate(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= 190 ? value : value.substring(0, 190);
    }
}
