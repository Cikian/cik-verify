package cn.cikian.captcha.server.portal.service;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.portal.common.PortalApiException;
import cn.cikian.captcha.server.portal.common.PortalRequestContext;
import cn.cikian.captcha.server.portal.common.PortalValidators;
import cn.cikian.captcha.server.portal.config.PortalProperties;
import cn.cikian.captcha.server.portal.domain.EmailCode;
import cn.cikian.captcha.server.portal.repository.EmailCodeRepository;
import cn.cikian.captcha.server.portal.repository.UserRepository;
import cn.cikian.captcha.server.portal.security.PortalEmailCodeHasher;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Optional;

/**
 * <p>
 * 邮箱验证码：6 位数字 + HMAC 摘要入库；发送前必须消费人机验证 ticket；
 * 重发间隔/每日邮箱上限/每日 IP 上限/最多校验次数均按 portal.email-code.* 配置
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Service
public class PortalEmailCodeService {

    private static final Logger log = LoggerFactory.getLogger(PortalEmailCodeService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration CLEANUP_INTERVAL = Duration.ofHours(1);
    private static final Duration RETENTION = Duration.ofHours(24);

    public static final String PURPOSE_REGISTER = PortalMailService.PURPOSE_REGISTER;
    public static final String PURPOSE_RESET_PASSWORD = PortalMailService.PURPOSE_RESET_PASSWORD;

    private final EmailCodeRepository emailCodeRepository;
    private final UserRepository userRepository;
    private final PortalCaptchaService captchaService;
    private final PortalMailService mailService;
    private final AuditService auditService;
    private final PortalProperties properties;
    private final Clock clock;
    private final PortalSessionService sessionService;

    private volatile Instant nextCleanupAt = Instant.EPOCH;

    public PortalEmailCodeService(EmailCodeRepository emailCodeRepository,
                                  UserRepository userRepository,
                                  PortalCaptchaService captchaService,
                                  PortalMailService mailService,
                                  AuditService auditService,
                                  PortalProperties properties,
                                  Clock clock,
                                  PortalSessionService sessionService) {
        this.emailCodeRepository = emailCodeRepository;
        this.userRepository = userRepository;
        this.captchaService = captchaService;
        this.mailService = mailService;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
        this.sessionService = sessionService;
    }

    /**
     * 发送邮箱验证码。先消费人机验证 ticket，再判断邮箱是否存在与频率限制。
     */
    public SendResult send(String email, String purpose, String captchaTicket,
                           HttpServletRequest request) {
        String normalizedEmail = PortalValidators.requireEmail(email);
        String normalizedPurpose = normalizePurpose(purpose);
        String secret = requireSecret(ErrorCode.EMAIL_SEND_FAILED);

        // 必须在发送前消费一次性 ticket，避免同一 ticket 反复探测邮箱是否注册
        captchaService.require(request, captchaTicket);

        String ip = PortalRequestContext.clientIp(request);
        Instant now = clock.instant();
        boolean registered = userRepository.findByEmail(normalizedEmail).isPresent();

        if (PURPOSE_REGISTER.equals(normalizedPurpose) && registered) {
            throw new ApiException(ErrorCode.EMAIL_ALREADY_REGISTERED,
                    ErrorCode.EMAIL_ALREADY_REGISTERED.getDefaultMessage());
        }
        boolean silent = PURPOSE_RESET_PASSWORD.equals(normalizedPurpose) && !registered;

        enforceIpLimit(ip, now);
        if (!silent) {
            enforceEmailLimits(normalizedEmail, normalizedPurpose, now);
        }
        if (silent) {
            // 防邮箱枚举：未知邮箱同样返回成功，但不入库、不发信
            log.info("portal_email_code_silent purpose={}", normalizedPurpose);
            auditService.recordAnonymous(normalizedEmail, AuditAction.EMAIL_CODE_SEND,
                    normalizedPurpose, "silent", ip);
            return new SendResult(properties.getEmailCode().getTtlSeconds(),
                    properties.getEmailCode().getResendSeconds());
        }

        String code = PortalEmailCodeHasher.generateCode(RANDOM);
        long codeId = persist(secret, normalizedEmail, normalizedPurpose, code, ip, now);
        try {
            mailService.sendVerificationCode(normalizedEmail, normalizedPurpose, code);
        } catch (RuntimeException e) {
            // 先落库再发信：发信失败回滚，避免用户收到不可用验证码或占用重发间隔
            try {
                emailCodeRepository.deleteById(codeId);
            } catch (RuntimeException cleanupError) {
                log.warn("portal_email_code_rollback_failed id={}", codeId);
            }
            throw e;
        }
        cleanupIfNeeded(now);
        auditService.recordAnonymous(normalizedEmail, AuditAction.EMAIL_CODE_SEND,
                normalizedPurpose, null, ip);
        return new SendResult(properties.getEmailCode().getTtlSeconds(),
                properties.getEmailCode().getResendSeconds());
    }

    /**
     * 仅生成并入库验证码（不发邮件）：供发送流程复用与集成测试直接签发，不对外暴露
     */
    public String issueCode(String email, String purpose, String ip) {
        String normalizedEmail = PortalValidators.requireEmail(email);
        String normalizedPurpose = normalizePurpose(purpose);
        String secret = requireSecret(ErrorCode.EMAIL_SEND_FAILED);
        String code = PortalEmailCodeHasher.generateCode(RANDOM);
        Instant now = clock.instant();
        persist(secret, normalizedEmail, normalizedPurpose, code, ip, now);
        cleanupIfNeeded(now);
        return code;
    }

    /**
     * 校验验证码；错误/过期/超过最大尝试次数统一 4100，成功后立即消费
     */
    public void verify(String email, String purpose, String code) {
        String normalizedEmail = PortalValidators.requireEmail(email);
        String normalizedPurpose = normalizePurpose(purpose);
        String secret = requireSecret(ErrorCode.EMAIL_CODE_INVALID);
        if (!PortalValidators.isSixDigitCode(code)) {
            throw new ApiException(ErrorCode.EMAIL_CODE_INVALID,
                    ErrorCode.EMAIL_CODE_INVALID.getDefaultMessage());
        }
        Instant now = clock.instant();
        Optional<EmailCode> active = emailCodeRepository.findActive(normalizedEmail, normalizedPurpose, now);
        if (active.isEmpty()) {
            throw new ApiException(ErrorCode.EMAIL_CODE_INVALID,
                    ErrorCode.EMAIL_CODE_INVALID.getDefaultMessage());
        }
        EmailCode record = active.get();
        if (record.attempts() >= properties.getEmailCode().getMaxAttempts()) {
            throw new ApiException(ErrorCode.EMAIL_CODE_INVALID,
                    ErrorCode.EMAIL_CODE_INVALID.getDefaultMessage());
        }
        emailCodeRepository.incrementAttempts(record.id());
        if (!PortalEmailCodeHasher.matches(secret, normalizedEmail, normalizedPurpose, code,
                record.codeHash())) {
            throw new ApiException(ErrorCode.EMAIL_CODE_INVALID,
                    ErrorCode.EMAIL_CODE_INVALID.getDefaultMessage());
        }
        emailCodeRepository.consume(record.id(), now);
    }

    public static String normalizePurpose(String purpose) {
        String value = purpose == null ? "" : purpose.trim().toUpperCase(Locale.ROOT);
        if (!PURPOSE_REGISTER.equals(value) && !PURPOSE_RESET_PASSWORD.equals(value)) {
            throw ApiException.invalidParam("purpose 只能是 REGISTER 或 RESET_PASSWORD");
        }
        return value;
    }

    private long persist(String secret, String email, String purpose, String code, String ip,
                         Instant now) {
        String codeHash = PortalEmailCodeHasher.hash(secret, email, purpose, code);
        Instant expiresAt = now.plusSeconds(properties.getEmailCode().getTtlSeconds());
        return emailCodeRepository.insert(email, purpose, codeHash, expiresAt, ip);
    }

    private String requireSecret(ErrorCode failureCode) {
        String secret = properties.getEmailCode().getSecret();
        if (secret == null || secret.isBlank() || secret.length() < 32) {
            log.error("portal_email_code_secret_missing"
                    + "（portal.email-code.secret 至少 32 字符且必须由环境变量注入）");
            throw new ApiException(failureCode, failureCode == ErrorCode.EMAIL_SEND_FAILED
                    ? ErrorCode.EMAIL_SEND_FAILED.getDefaultMessage()
                    : ErrorCode.EMAIL_CODE_INVALID.getDefaultMessage());
        }
        return secret;
    }

    private void enforceIpLimit(String ip, Instant now) {
        if (ip == null || ip.isBlank()) {
            return;
        }
        long limit = properties.getEmailCode().getDailyLimitPerIp();
        long count = emailCodeRepository.countByIpSince(ip, startOfToday(now));
        if (count >= limit) {
            throw PortalApiException.rateLimited("当前网络今日验证码发送次数已达上限", secondsUntilTomorrow(now));
        }
    }

    private void enforceEmailLimits(String email, String purpose, Instant now) {
        long resendSeconds = Math.max(1, properties.getEmailCode().getResendSeconds());
        Optional<Instant> lastSent = emailCodeRepository.lastSentAt(email, purpose);
        if (lastSent.isPresent()) {
            Instant nextAllowed = lastSent.get().plusSeconds(resendSeconds);
            if (nextAllowed.isAfter(now)) {
                long wait = Math.max(1L, Duration.between(now, nextAllowed).getSeconds());
                throw PortalApiException.rateLimited("验证码发送过于频繁，请 " + wait + " 秒后重试", wait);
            }
        }
        long dailyLimit = properties.getEmailCode().getDailyLimitPerEmail();
        long todayCount = emailCodeRepository.countByEmailSince(email, startOfToday(now));
        if (todayCount >= dailyLimit) {
            throw PortalApiException.rateLimited("今日该邮箱验证码发送次数已达上限",
                    secondsUntilTomorrow(now));
        }
    }

    private Instant startOfToday(Instant now) {
        return LocalDate.now(clock).atStartOfDay(clock.getZone()).toInstant();
    }

    private long secondsUntilTomorrow(Instant now) {
        Instant tomorrow = LocalDate.now(clock).plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        return Math.max(1L, Duration.between(now, tomorrow).getSeconds());
    }

    private void cleanupIfNeeded(Instant now) {
        if (now.isBefore(nextCleanupAt)) {
            return;
        }
        nextCleanupAt = now.plus(CLEANUP_INTERVAL);
        try {
            emailCodeRepository.deleteOlderThan(now.minus(RETENTION));
            sessionService.cleanupExpired();
        } catch (RuntimeException e) {
            log.warn("portal_cleanup_failed error={}", e.getClass().getSimpleName());
        }
    }

    /**
     * 发送结果：验证码有效期与重发间隔
     */
    public record SendResult(int expiresInSeconds, int resendAfterSeconds) {
    }
}
