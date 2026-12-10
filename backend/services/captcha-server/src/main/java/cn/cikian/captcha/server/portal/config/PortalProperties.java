package cn.cikian.captcha.server.portal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * <p>
 * 客户门户配置：会话、邮件验证码、Cookie、来源校验与注册策略
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@ConfigurationProperties(prefix = "portal")
public class PortalProperties {

    /** 注册后默认套餐编码 */
    private String defaultPlanCode = "TRIAL";
    /** 是否开放注册 */
    private boolean registrationEnabled = true;
    /** 会话有效期（小时） */
    private int sessionTtlHours = 168;
    /** 门户公网地址，用于 Cookie/Origin 校验与邮件链接 */
    private String publicBaseUrl = "http://127.0.0.1:5175";
    /** 允许的 Origin 列表（逗号分隔）；为空时使用 publicBaseUrl 的 origin */
    private String allowedOrigins = "";
    /** 是否校验状态变更请求的 Origin（生产 true） */
    private boolean originCheck = true;
    /** 会话 Cookie 名称 */
    private String cookieName = "ck_portal_session";
    /** 会话 Cookie 是否带 Secure（本地 http 开发设为 false） */
    private boolean cookieSecure = true;
    /** 应用 appId 前缀 */
    private String appIdPrefix = "ck";
    /** 应用名称最大长度 */
    private int appNameMaxLength = 40;
    /** 客服邮箱（展示在门户与邮件中） */
    private String supportEmail = "noreply@cikian.cn";
    /** 连续登录失败多少次后要求人机验证 */
    private int loginCaptchaAfterFailures = 3;
    /** 连续登录失败多少次后锁定 */
    private int loginMaxFailures = 5;
    /** 锁定时长（分钟） */
    private int loginLockMinutes = 15;
    /** 审计日志保留天数（0 表示不清理） */
    private int auditRetentionDays = 180;

    private final EmailCode emailCode = new EmailCode();
    private final Mail mail = new Mail();

    public String getDefaultPlanCode() {
        return defaultPlanCode;
    }

    public void setDefaultPlanCode(String defaultPlanCode) {
        this.defaultPlanCode = defaultPlanCode;
    }

    public boolean isRegistrationEnabled() {
        return registrationEnabled;
    }

    public void setRegistrationEnabled(boolean registrationEnabled) {
        this.registrationEnabled = registrationEnabled;
    }

    public int getSessionTtlHours() {
        return sessionTtlHours;
    }

    public void setSessionTtlHours(int sessionTtlHours) {
        this.sessionTtlHours = sessionTtlHours;
    }

    public String getPublicBaseUrl() {
        return publicBaseUrl;
    }

    public void setPublicBaseUrl(String publicBaseUrl) {
        this.publicBaseUrl = publicBaseUrl;
    }

    public String getAllowedOrigins() {
        return allowedOrigins;
    }

    public void setAllowedOrigins(String allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    public boolean isOriginCheck() {
        return originCheck;
    }

    public void setOriginCheck(boolean originCheck) {
        this.originCheck = originCheck;
    }

    public String getCookieName() {
        return cookieName;
    }

    public void setCookieName(String cookieName) {
        this.cookieName = cookieName;
    }

    public boolean isCookieSecure() {
        return cookieSecure;
    }

    public void setCookieSecure(boolean cookieSecure) {
        this.cookieSecure = cookieSecure;
    }

    public String getAppIdPrefix() {
        return appIdPrefix;
    }

    public void setAppIdPrefix(String appIdPrefix) {
        this.appIdPrefix = appIdPrefix;
    }

    public int getAppNameMaxLength() {
        return appNameMaxLength;
    }

    public void setAppNameMaxLength(int appNameMaxLength) {
        this.appNameMaxLength = appNameMaxLength;
    }

    public String getSupportEmail() {
        return supportEmail;
    }

    public void setSupportEmail(String supportEmail) {
        this.supportEmail = supportEmail;
    }

    public int getLoginCaptchaAfterFailures() {
        return loginCaptchaAfterFailures;
    }

    public void setLoginCaptchaAfterFailures(int loginCaptchaAfterFailures) {
        this.loginCaptchaAfterFailures = loginCaptchaAfterFailures;
    }

    public int getLoginMaxFailures() {
        return loginMaxFailures;
    }

    public void setLoginMaxFailures(int loginMaxFailures) {
        this.loginMaxFailures = loginMaxFailures;
    }

    public int getLoginLockMinutes() {
        return loginLockMinutes;
    }

    public void setLoginLockMinutes(int loginLockMinutes) {
        this.loginLockMinutes = loginLockMinutes;
    }

    public int getAuditRetentionDays() {
        return auditRetentionDays;
    }

    public void setAuditRetentionDays(int auditRetentionDays) {
        this.auditRetentionDays = auditRetentionDays;
    }

    public EmailCode getEmailCode() {
        return emailCode;
    }

    public Mail getMail() {
        return mail;
    }

    /**
     * <p>
     * 邮箱验证码策略
     * </p>
     */
    public static class EmailCode {

        /** 验证码有效期（秒） */
        private int ttlSeconds = 600;
        /** 同一邮箱重发间隔（秒） */
        private int resendSeconds = 60;
        /** 同一邮箱每日上限 */
        private int dailyLimitPerEmail = 10;
        /** 同一 IP 每日上限 */
        private int dailyLimitPerIp = 20;
        /** 最多校验次数 */
        private int maxAttempts = 5;
        /** 验证码 HMAC 密钥（至少 32 字符，必须由环境变量注入） */
        private String secret = "";

        public int getTtlSeconds() {
            return ttlSeconds;
        }

        public void setTtlSeconds(int ttlSeconds) {
            this.ttlSeconds = ttlSeconds;
        }

        public int getResendSeconds() {
            return resendSeconds;
        }

        public void setResendSeconds(int resendSeconds) {
            this.resendSeconds = resendSeconds;
        }

        public int getDailyLimitPerEmail() {
            return dailyLimitPerEmail;
        }

        public void setDailyLimitPerEmail(int dailyLimitPerEmail) {
            this.dailyLimitPerEmail = dailyLimitPerEmail;
        }

        public int getDailyLimitPerIp() {
            return dailyLimitPerIp;
        }

        public void setDailyLimitPerIp(int dailyLimitPerIp) {
            this.dailyLimitPerIp = dailyLimitPerIp;
        }

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }
    }

    /**
     * <p>
     * 门户邮件展示配置（SMTP 连接仍使用 spring.mail.*）
     * </p>
     */
    public static class Mail {

        /** 发件人显示名 */
        private String fromName = "CikVerify";
        /** 发件地址；为空时使用 spring.mail.username */
        private String fromAddress = "";
        /** 回复地址；为空时不设置 */
        private String replyTo = "";

        public String getFromName() {
            return fromName;
        }

        public void setFromName(String fromName) {
            this.fromName = fromName;
        }

        public String getFromAddress() {
            return fromAddress;
        }

        public void setFromAddress(String fromAddress) {
            this.fromAddress = fromAddress;
        }

        public String getReplyTo() {
            return replyTo;
        }

        public void setReplyTo(String replyTo) {
            this.replyTo = replyTo;
        }
    }
}
