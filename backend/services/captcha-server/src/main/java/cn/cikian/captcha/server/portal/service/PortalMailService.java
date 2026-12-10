package cn.cikian.captcha.server.portal.service;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.portal.config.PortalProperties;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * <p>
 * 门户邮件：HTML + 纯文本兜底；发件人显示名/地址/reply-to 来自 portal.mail，
 * 地址为空时回退 spring.mail.username；发送失败统一 EMAIL_SEND_FAILED，日志不打印验证码明文
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Service
public class PortalMailService {

    private static final Logger log = LoggerFactory.getLogger(PortalMailService.class);

    public static final String PURPOSE_REGISTER = "REGISTER";
    public static final String PURPOSE_RESET_PASSWORD = "RESET_PASSWORD";

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final PortalProperties properties;
    private final Environment environment;

    public PortalMailService(ObjectProvider<JavaMailSender> mailSenderProvider,
                             PortalProperties properties, Environment environment) {
        this.mailSenderProvider = mailSenderProvider;
        this.properties = properties;
        this.environment = environment;
    }

    /**
     * 发送验证码邮件；任何失败都转为 4110，绝不把验证码写进日志
     */
    public void sendVerificationCode(String email, String purpose, String code) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            log.error("portal_mail_unavailable reason=no JavaMailSender（检查 spring.mail.host 配置）");
            throw new ApiException(ErrorCode.EMAIL_SEND_FAILED, ErrorCode.EMAIL_SEND_FAILED.getDefaultMessage());
        }
        String fromAddress = resolveFromAddress();
        if (fromAddress == null) {
            log.error("portal_mail_unavailable reason=from address missing"
                    + "（检查 portal.mail.from-address 或 spring.mail.username）");
            throw new ApiException(ErrorCode.EMAIL_SEND_FAILED, ErrorCode.EMAIL_SEND_FAILED.getDefaultMessage());
        }
        int ttlMinutes = Math.max(1, properties.getEmailCode().getTtlSeconds() / 60);
        boolean reset = PURPOSE_RESET_PASSWORD.equals(purpose);
        String subject = reset ? "CikVerify 密码重置验证码" : "CikVerify 注册验证码";
        String text = reset
                ? "您正在重置 CikVerify 客户账号密码，验证码：" + code + "，" + ttlMinutes
                + " 分钟内有效。若非本人操作请忽略本邮件。"
                : "您正在注册 CikVerify 客户账号，验证码：" + code + "，" + ttlMinutes
                + " 分钟内有效。若非本人操作请忽略本邮件。";
        String html = renderHtml(reset, code, ttlMinutes);
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            String fromName = properties.getMail().getFromName();
            helper.setFrom(fromName == null || fromName.isBlank()
                    ? new InternetAddress(fromAddress)
                    : new InternetAddress(fromAddress, fromName, StandardCharsets.UTF_8.name()));
            String replyTo = properties.getMail().getReplyTo();
            if (replyTo != null && !replyTo.isBlank()) {
                helper.setReplyTo(replyTo.trim());
            }
            helper.setTo(email);
            helper.setSubject(subject);
            helper.setText(text, html);
            sender.send(message);
            log.info("portal_mail_sent purpose={} recipient={}", purpose, maskEmail(email));
        } catch (MailException | jakarta.mail.MessagingException | UnsupportedEncodingException e) {
            log.warn("portal_mail_failed purpose={} recipient={} error={}", purpose, maskEmail(email),
                    e.getClass().getSimpleName());
            throw new ApiException(ErrorCode.EMAIL_SEND_FAILED, ErrorCode.EMAIL_SEND_FAILED.getDefaultMessage());
        } catch (RuntimeException e) {
            log.warn("portal_mail_failed purpose={} recipient={} error={}", purpose, maskEmail(email),
                    e.getClass().getSimpleName());
            throw new ApiException(ErrorCode.EMAIL_SEND_FAILED, ErrorCode.EMAIL_SEND_FAILED.getDefaultMessage());
        }
    }

    private String resolveFromAddress() {
        String configured = properties.getMail().getFromAddress();
        if (configured != null && !configured.isBlank()) {
            return configured.trim();
        }
        String username = environment.getProperty("spring.mail.username", "");
        return username == null || username.isBlank() ? null : username.trim();
    }

    private String renderHtml(boolean reset, String code, int ttlMinutes) {
        String title = reset ? "重置密码验证码" : "注册验证码";
        String intro = reset
                ? "您正在重置 CikVerify 客户账号密码，请在页面中输入以下验证码："
                : "您正在注册 CikVerify 客户账号，请在页面中输入以下验证码：";
        return """
                <!DOCTYPE html>
                <html lang="zh-CN">
                <head><meta charset="UTF-8"/><title>%s</title></head>
                <body style="margin:0;padding:0;background:#f5f6fa;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,'Helvetica Neue',Arial,'PingFang SC','Microsoft YaHei',sans-serif;">
                  <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="padding:32px 12px;">
                    <tr><td align="center">
                      <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="max-width:520px;background:#ffffff;border-radius:12px;padding:32px;border:1px solid #e8eaf2;">
                        <tr><td style="font-size:18px;font-weight:600;color:#1f2440;padding-bottom:12px;">CikVerify</td></tr>
                        <tr><td style="font-size:15px;color:#4b5268;line-height:24px;padding-bottom:20px;">%s</td></tr>
                        <tr><td align="center" style="padding:8px 0 20px 0;">
                          <div style="display:inline-block;padding:14px 28px;border-radius:10px;background:#eef0ff;color:#5b6cff;font-size:30px;font-weight:700;letter-spacing:8px;font-family:'SFMono-Regular',Consolas,monospace;">%s</div>
                        </td></tr>
                        <tr><td style="font-size:13px;color:#7b8198;line-height:22px;padding-bottom:8px;">验证码 %d 分钟内有效，请勿将验证码告诉他人。</td></tr>
                        <tr><td style="font-size:13px;color:#7b8198;line-height:22px;">若非本人操作，请忽略本邮件。</td></tr>
                        <tr><td style="border-top:1px solid #e8eaf2;padding-top:16px;font-size:12px;color:#9aa0b4;">此邮件由系统自动发送，请勿直接回复。</td></tr>
                      </table>
                    </td></tr>
                  </table>
                </body>
                </html>
                """.formatted(title, intro, code, ttlMinutes);
    }

    private static String maskEmail(String email) {
        if (email == null) {
            return "-";
        }
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        String local = email.substring(0, at);
        String visible = local.length() <= 2 ? local.substring(0, 1) : local.substring(0, 2);
        return visible + "***" + email.substring(at).toLowerCase(Locale.ROOT);
    }
}
