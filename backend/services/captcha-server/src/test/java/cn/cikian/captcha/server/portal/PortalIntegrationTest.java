package cn.cikian.captcha.server.portal;

import cn.cikian.captcha.client.ticket.CaptchaTicketService;
import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.config.AppRegistry;
import cn.cikian.captcha.server.portal.service.PortalEmailCodeService;
import cn.cikian.captcha.server.portal.service.PortalMailService;
import cn.cikian.captcha.server.portal.support.PortalTestHttp;
import cn.cikian.captcha.server.support.RedisTestSupport;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

/**
 * <p>
 * 门户接口 Spring 集成测试：注册 → me → 建应用 → 改名 → 轮换 → 用量 → 删除，
 * 以及登录风控、改密/重置密码、会话失效、应用归属隔离；
 * 邮件与线上验证码不真实调用（验证码通过服务方法直接签发、ticket 使用内存存储）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "captcha.local-cache-enabled=false"
})
class PortalIntegrationTest {

    private static final String PASSWORD = "Abc12345";
    private static final String NEW_PASSWORD = "NewAbc123";
    private static final String NICKNAME = "小明";
    private static final String IP = "127.0.0.1";

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PortalEmailCodeService emailCodeService;

    @Autowired
    private CaptchaTicketService captchaTicketService;

    @Autowired
    private AppRegistry appRegistry;

    /** 替换真实邮件发送：捕获验证码，测试不访问 SMTP */
    @MockitoBean
    private PortalMailService mailService;

    private final Map<String, String> sentCodes = new ConcurrentHashMap<>();

    @BeforeEach
    void setUp() {
        cleanupData();
        sentCodes.clear();
        doAnswer(invocation -> {
            sentCodes.put(invocation.getArgument(0) + "|" + invocation.getArgument(1),
                    invocation.getArgument(2));
            return null;
        }).when(mailService).sendVerificationCode(anyString(), anyString(), anyString());
    }

    @AfterEach
    void tearDown() {
        cleanupData();
    }

    @Test
    void metaIsPublicAndNoStore() throws Exception {
        HttpResponse<String> response = PortalTestHttp.get(port, "/portal/v1/meta");
        assertEquals(200, response.statusCode(), response.body());
        assertEquals(200, PortalTestHttp.code(response));
        assertTrue(PortalTestHttp.header(response, "Cache-Control").contains("no-store"));

        JsonObject data = PortalTestHttp.data(response);
        JsonObject service = data.getAsJsonObject("service");
        assertEquals("CikVerify", service.get("name").getAsString());
        assertEquals("1.0.0", service.get("version").getAsString());
        assertEquals("/console/docs", service.get("docsPath").getAsString());
        assertEquals(5, data.getAsJsonArray("captchaTypes").size());

        JsonArray plans = data.getAsJsonArray("plans");
        assertTrue(plans.size() >= 1);
        JsonObject trial = null;
        for (int i = 0; i < plans.size(); i++) {
            JsonObject plan = plans.get(i).getAsJsonObject();
            assertFalse(plan.get("current").getAsBoolean());
            assertTrue(plan.has("maxApps"));
            assertTrue(plan.has("allowedTypes"));
            assertTrue(plan.has("quotas"));
            assertFalse(plan.has("builtin"));
            if ("TRIAL".equals(plan.get("code").getAsString())) {
                trial = plan;
            }
        }
        assertNotNull(trial);
        assertEquals(1, trial.get("maxApps").getAsInt());
        assertEquals(2, trial.getAsJsonArray("allowedTypes").size());
        assertFalse(response.body().contains("appSecret"));
    }

    @Test
    void meRequiresSession() throws Exception {
        HttpResponse<String> response = PortalTestHttp.get(port, "/portal/v1/auth/me");
        assertEquals(401, response.statusCode());
        assertEquals(4012, PortalTestHttp.code(response));

        HttpResponse<String> apps = PortalTestHttp.get(port, "/portal/v1/apps");
        assertEquals(401, apps.statusCode());
        assertEquals(4012, PortalTestHttp.code(apps));
    }

    @Test
    void registerThenManageAppLifecycle() throws Exception {
        String email = uniqueEmail();
        HttpResponse<String> register = registerUser(email, PASSWORD);
        assertEquals(200, register.statusCode(), register.body());
        assertEquals(200, PortalTestHttp.code(register));

        String setCookie = PortalTestHttp.setCookieHeader(register).orElseThrow();
        assertTrue(setCookie.contains("HttpOnly"), setCookie);
        assertTrue(setCookie.contains("SameSite=Lax"), setCookie);
        assertTrue(setCookie.contains("Path=/"), setCookie);
        assertTrue(setCookie.contains("Max-Age=" + (168 * 3600)), setCookie);

        JsonObject registeredUser = PortalTestHttp.data(register).getAsJsonObject("user");
        assertEquals(email, registeredUser.get("email").getAsString());
        assertEquals("TRIAL", registeredUser.getAsJsonObject("plan").get("code").getAsString());
        assertTrue(PortalTestHttp.data(register).get("sessionExpiresAt").getAsString().contains("+"));

        String cookie = PortalTestHttp.sessionCookie(register);
        assertNotNull(cookie);

        HttpResponse<String> me = PortalTestHttp.get(port, "/portal/v1/auth/me", cookie);
        assertEquals(200, me.statusCode(), me.body());
        JsonObject meData = PortalTestHttp.data(me);
        assertEquals(0, meData.get("appCount").getAsInt());
        assertEquals(email, meData.getAsJsonObject("user").get("email").getAsString());
        assertTrue(meData.getAsJsonObject("user").getAsJsonObject("plan").has("maxApps"));
        assertFalse(me.body().contains("password"));

        HttpResponse<String> created = PortalTestHttp.send(port, "POST", "/portal/v1/apps", cookie,
                "{\"name\":\"我的商城\"}");
        assertEquals(200, created.statusCode(), created.body());
        JsonObject createdData = PortalTestHttp.data(created);
        String appId = createdData.getAsJsonObject("app").get("appId").getAsString();
        assertTrue(appId.matches("^ck[a-z0-9]{8}$"), appId);
        String secret = createdData.get("secret").getAsString();
        assertEquals(43, secret.length());
        JsonObject app = createdData.getAsJsonObject("app");
        assertEquals("我的商城", app.get("name").getAsString());
        assertTrue(app.get("enabled").getAsBoolean());
        assertEquals("SLIDER", app.get("defaultType").getAsString());
        assertEquals(2, app.getAsJsonArray("allowedTypes").size());
        assertEquals("TRIAL", app.get("planCode").getAsString());
        assertEquals(0, app.getAsJsonObject("usageToday").get("challenge").getAsLong());
        assertFalse(app.has("appSecret"));
        assertFalse(app.has("secret"));

        HttpResponse<String> list = PortalTestHttp.get(port, "/portal/v1/apps", cookie);
        assertEquals(200, list.statusCode());
        JsonArray apps = PortalTestHttp.json(list).getAsJsonArray("data");
        assertFalse(list.body().contains(secret));
        assertEquals(1, apps.size());

        JsonObject meAfterCreate = PortalTestHttp.data(
                PortalTestHttp.get(port, "/portal/v1/auth/me", cookie));
        assertEquals(1, meAfterCreate.get("appCount").getAsInt());

        HttpResponse<String> renamed = PortalTestHttp.send(port, "PUT", "/portal/v1/apps/" + appId,
                cookie, "{\"name\":\"新名称\"}");
        assertEquals(200, renamed.statusCode(), renamed.body());
        assertEquals("新名称", PortalTestHttp.data(renamed).get("name").getAsString());

        HttpResponse<String> rotated = PortalTestHttp.send(port, "POST",
                "/portal/v1/apps/" + appId + "/rotate-secret", cookie, null);
        assertEquals(200, rotated.statusCode(), rotated.body());
        JsonObject rotateData = PortalTestHttp.data(rotated);
        String newSecret = rotateData.get("secret").getAsString();
        assertEquals(43, newSecret.length());
        assertNotEquals(secret, newSecret);
        assertEquals("current", rotateData.get("secretType").getAsString());
        assertNotNull(rotateData.get("previousSecretExpiresAt"));
        assertFalse(rotateData.get("previousSecretExpiresAt").isJsonNull());

        LocalDate today = LocalDate.now();
        HttpResponse<String> usage = PortalTestHttp.get(port,
                "/portal/v1/apps/" + appId + "/usage?from=" + today.minusDays(2) + "&to=" + today,
                cookie);
        assertEquals(200, usage.statusCode(), usage.body());
        JsonArray items = PortalTestHttp.data(usage).getAsJsonArray("items");
        assertEquals(3, items.size());
        assertEquals(today.minusDays(2).toString(),
                items.get(0).getAsJsonObject().get("date").getAsString());

        HttpResponse<String> tooManyApps = PortalTestHttp.send(port, "POST", "/portal/v1/apps", cookie,
                "{\"name\":\"第二个应用\"}");
        assertEquals(200, tooManyApps.statusCode(), tooManyApps.body());
        assertEquals(4106, PortalTestHttp.code(tooManyApps));
        assertEquals(1, PortalTestHttp.data(tooManyApps).get("maxApps").getAsInt());

        HttpResponse<String> audit = PortalTestHttp.get(port, "/portal/v1/audit?limit=50", cookie);
        assertEquals(200, audit.statusCode(), audit.body());
        JsonArray auditItems = PortalTestHttp.json(audit).getAsJsonArray("data");
        boolean hasAppCreate = false;
        for (int i = 0; i < auditItems.size(); i++) {
            JsonObject item = auditItems.get(i).getAsJsonObject();
            if ("APP_CREATE".equals(item.get("action").getAsString())) {
                hasAppCreate = true;
                assertEquals("创建应用", item.get("actionLabel").getAsString());
                assertEquals(appId, item.get("target").getAsString());
            }
        }
        assertTrue(hasAppCreate);
        assertFalse(audit.body().contains(secret));

        HttpResponse<String> disabled = PortalTestHttp.send(port, "POST",
                "/portal/v1/apps/" + appId + "/disable", cookie, null);
        assertEquals(200, disabled.statusCode(), disabled.body());
        assertFalse(PortalTestHttp.data(disabled).get("enabled").getAsBoolean());
        HttpResponse<String> enabled = PortalTestHttp.send(port, "POST",
                "/portal/v1/apps/" + appId + "/enable", cookie, null);
        assertTrue(PortalTestHttp.data(enabled).get("enabled").getAsBoolean());

        HttpResponse<String> deleted = PortalTestHttp.send(port, "DELETE",
                "/portal/v1/apps/" + appId, cookie, null);
        assertEquals(200, deleted.statusCode(), deleted.body());
        assertTrue(PortalTestHttp.booleanData(deleted));

        HttpResponse<String> gone = PortalTestHttp.get(port, "/portal/v1/apps/" + appId, cookie);
        assertEquals(404, gone.statusCode());
        assertEquals(4107, PortalTestHttp.code(gone));
    }

    @Test
    void registerRejectsWrongOrExpiredCode() throws Exception {
        String email = uniqueEmail();
        emailCodeService.issueCode(email, PortalEmailCodeService.PURPOSE_REGISTER, IP);
        HttpResponse<String> wrong = PortalTestHttp.send(port, "POST", "/portal/v1/auth/register",
                null, registerBody(email, "000000", PASSWORD));
        assertEquals(200, wrong.statusCode());
        assertEquals(4100, PortalTestHttp.code(wrong));

        HttpResponse<String> noCode = PortalTestHttp.send(port, "POST", "/portal/v1/auth/register",
                null, registerBody(uniqueEmail(), null, PASSWORD));
        assertEquals(4100, PortalTestHttp.code(noCode));

        HttpResponse<String> weakPassword = PortalTestHttp.send(port, "POST",
                "/portal/v1/auth/register", null, registerBody(uniqueEmail(), "123456", "short"));
        assertEquals(400, weakPassword.statusCode());
        assertEquals(403, PortalTestHttp.code(weakPassword));
    }

    @Test
    void registerRejectsDuplicateEmail() throws Exception {
        String email = uniqueEmail();
        HttpResponse<String> first = registerUser(email, PASSWORD);
        assertEquals(200, first.statusCode(), first.body());

        HttpResponse<String> second = registerUser(email, PASSWORD);
        assertEquals(200, second.statusCode());
        assertEquals(4108, PortalTestHttp.code(second));
    }

    @Test
    void emailCodeRequiresValidCaptchaTicket() throws Exception {
        String email = uniqueEmail();
        HttpResponse<String> invalid = PortalTestHttp.send(port, "POST",
                "/portal/v1/auth/email-code", null, """
                        {"email":"%s","purpose":"REGISTER","captchaTicket":"invalid-ticket"}
                        """.formatted(email));
        assertEquals(200, invalid.statusCode(), invalid.body());
        assertEquals(4105, PortalTestHttp.code(invalid));

        HttpResponse<String> missing = PortalTestHttp.send(port, "POST",
                "/portal/v1/auth/email-code", null,
                "{\"email\":\"" + email + "\",\"purpose\":\"REGISTER\"}");
        assertEquals(4105, PortalTestHttp.code(missing));
    }

    @Test
    void loginRequiresCaptchaAfterFailuresThenLocks() throws Exception {
        String email = uniqueEmail();
        HttpResponse<String> register = registerUser(email, PASSWORD);
        assertEquals(200, register.statusCode(), register.body());
        String registerCookie = PortalTestHttp.sessionCookie(register);
        assertNotNull(registerCookie);

        for (int i = 0; i < 3; i++) {
            HttpResponse<String> failed = login(email, "WrongPass1", null);
            assertEquals(200, failed.statusCode());
            assertEquals(4101, PortalTestHttp.code(failed));
        }
        HttpResponse<String> captchaRequired = login(email, "WrongPass1", null);
        assertEquals(4104, PortalTestHttp.code(captchaRequired));
        assertTrue(PortalTestHttp.data(captchaRequired).get("requiresCaptcha").getAsBoolean());

        String ticket = captchaTicketService.issue(IP, PortalTestHttp.DEFAULT_UA);
        HttpResponse<String> failedWithCaptcha = login(email, "WrongPass1", ticket);
        assertEquals(4101, PortalTestHttp.code(failedWithCaptcha));

        String ticket2 = captchaTicketService.issue(IP, PortalTestHttp.DEFAULT_UA);
        HttpResponse<String> locked = login(email, "WrongPass1", ticket2);
        assertEquals(4102, PortalTestHttp.code(locked));
        assertTrue(PortalTestHttp.json(locked).get("msg").getAsString().contains("分钟"));

        HttpResponse<String> lockedEvenWithCorrectPassword = login(email, PASSWORD, null);
        assertEquals(4102, PortalTestHttp.code(lockedEvenWithCorrectPassword));

        assertEquals(5, jdbcTemplate.queryForObject(
                "SELECT failed_login_count FROM captcha_user WHERE email = ?", Integer.class, email));
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT locked_until FROM captcha_user WHERE email = ?", Object.class, email));

        HttpResponse<String> audit = PortalTestHttp.get(port, "/portal/v1/audit?limit=50",
                registerCookie);
        JsonArray audits = PortalTestHttp.json(audit).getAsJsonArray("data");
        boolean hasLoginFailed = false;
        for (int i = 0; i < audits.size(); i++) {
            if ("USER_LOGIN_FAILED".equals(audits.get(i).getAsJsonObject().get("action").getAsString())) {
                hasLoginFailed = true;
            }
        }
        assertTrue(hasLoginFailed);
    }

    @Test
    void loginChangePasswordAndLogoutAllSessions() throws Exception {
        String email = uniqueEmail();
        HttpResponse<String> register = registerUser(email, PASSWORD);
        String registerCookie = PortalTestHttp.sessionCookie(register);

        HttpResponse<String> login = login(email, PASSWORD, null);
        assertEquals(200, login.statusCode(), login.body());
        String loginCookie = PortalTestHttp.sessionCookie(login);
        assertNotNull(loginCookie);

        HttpResponse<String> wrongCurrent = PortalTestHttp.send(port, "POST",
                "/portal/v1/auth/password", loginCookie, """
                        {"currentPassword":"WrongPass1","newPassword":"%s"}
                        """.formatted(NEW_PASSWORD));
        assertEquals(200, wrongCurrent.statusCode());
        assertEquals(4101, PortalTestHttp.code(wrongCurrent));

        HttpResponse<String> changed = PortalTestHttp.send(port, "POST", "/portal/v1/auth/password",
                loginCookie, """
                        {"currentPassword":"%s","newPassword":"%s"}
                        """.formatted(PASSWORD, NEW_PASSWORD));
        assertEquals(200, changed.statusCode(), changed.body());
        assertTrue(PortalTestHttp.booleanData(changed));

        assertEquals(200, PortalTestHttp.get(port, "/portal/v1/auth/me", loginCookie).statusCode());
        assertEquals(401, PortalTestHttp.get(port, "/portal/v1/auth/me", registerCookie).statusCode());

        HttpResponse<String> oldPassword = login(email, PASSWORD, null);
        assertEquals(4101, PortalTestHttp.code(oldPassword));
        HttpResponse<String> newPassword = login(email, NEW_PASSWORD, null);
        assertEquals(200, newPassword.statusCode(), newPassword.body());
        String newCookie = PortalTestHttp.sessionCookie(newPassword);

        HttpResponse<String> logoutAll = PortalTestHttp.send(port, "POST",
                "/portal/v1/auth/logout-all", newCookie, null);
        assertEquals(200, logoutAll.statusCode());
        assertTrue(PortalTestHttp.booleanData(logoutAll));
        assertEquals(401, PortalTestHttp.get(port, "/portal/v1/auth/me", newCookie).statusCode());
    }

    @Test
    void resetPasswordInvalidatesAllSessions() throws Exception {
        String email = uniqueEmail();
        HttpResponse<String> register = registerUser(email, PASSWORD);
        String cookie = PortalTestHttp.sessionCookie(register);
        assertEquals(200, PortalTestHttp.get(port, "/portal/v1/auth/me", cookie).statusCode());

        String code = emailCodeService.issueCode(email,
                PortalEmailCodeService.PURPOSE_RESET_PASSWORD, IP);
        HttpResponse<String> reset = PortalTestHttp.send(port, "POST",
                "/portal/v1/auth/password/reset", null, """
                        {"email":"%s","code":"%s","password":"%s"}
                        """.formatted(email, code, NEW_PASSWORD));
        assertEquals(200, reset.statusCode(), reset.body());
        assertTrue(PortalTestHttp.booleanData(reset));

        assertEquals(401, PortalTestHttp.get(port, "/portal/v1/auth/me", cookie).statusCode());
        assertEquals(4101, PortalTestHttp.code(login(email, PASSWORD, null)));
        assertEquals(200, login(email, NEW_PASSWORD, null).statusCode());
    }

    @Test
    void otherUsersAppIsNotVisible() throws Exception {
        String ownerEmail = uniqueEmail();
        String ownerCookie = PortalTestHttp.sessionCookie(registerUser(ownerEmail, PASSWORD));
        HttpResponse<String> created = PortalTestHttp.send(port, "POST", "/portal/v1/apps",
                ownerCookie, "{\"name\":\"归属测试\"}");
        String appId = PortalTestHttp.data(created).getAsJsonObject("app").get("appId").getAsString();

        String otherCookie = PortalTestHttp.sessionCookie(registerUser(uniqueEmail(), PASSWORD));
        HttpResponse<String> otherGet = PortalTestHttp.get(port, "/portal/v1/apps/" + appId, otherCookie);
        assertEquals(404, otherGet.statusCode());
        assertEquals(4107, PortalTestHttp.code(otherGet));
        HttpResponse<String> otherDelete = PortalTestHttp.send(port, "DELETE",
                "/portal/v1/apps/" + appId, otherCookie, null);
        assertEquals(404, otherDelete.statusCode());
    }

    @Test
    void emailCodeSendFlowUsesCaptchaAndRespectsRateLimits() throws Exception {
        String email = uniqueEmail();
        String ticket = captchaTicketService.issue(IP, PortalTestHttp.DEFAULT_UA);
        HttpResponse<String> sent = sendEmailCode(email, "REGISTER", ticket);
        assertEquals(200, sent.statusCode(), sent.body());
        assertEquals(200, PortalTestHttp.code(sent));
        JsonObject sendData = PortalTestHttp.data(sent);
        assertEquals(600, sendData.get("expiresInSeconds").getAsInt());
        assertEquals(60, sendData.get("resendAfterSeconds").getAsInt());
        String code = sentCodes.get(email + "|REGISTER");
        assertNotNull(code);
        assertTrue(code.matches("^[0-9]{6}$"));

        // 同一邮箱 60 秒内重发：429 + Retry-After + data.retryAfterSeconds
        String ticket2 = captchaTicketService.issue(IP, PortalTestHttp.DEFAULT_UA);
        HttpResponse<String> tooFast = sendEmailCode(email, "REGISTER", ticket2);
        assertEquals(429, tooFast.statusCode(), tooFast.body());
        assertEquals(4291, PortalTestHttp.code(tooFast));
        assertFalse(PortalTestHttp.header(tooFast, "Retry-After").isBlank());
        assertTrue(PortalTestHttp.data(tooFast).get("retryAfterSeconds").getAsLong() >= 1);

        // ticket 一次性：重复使用同一 ticket 返回 4105
        HttpResponse<String> replayed = sendEmailCode(email, "REGISTER", ticket);
        assertEquals(4105, PortalTestHttp.code(replayed));

        // 使用真实下发的验证码完成注册
        HttpResponse<String> register = PortalTestHttp.send(port, "POST", "/portal/v1/auth/register",
                null, registerBody(email, code, PASSWORD));
        assertEquals(200, register.statusCode(), register.body());

        // 已注册邮箱请求注册验证码：4108
        String ticket3 = captchaTicketService.issue(IP, PortalTestHttp.DEFAULT_UA);
        HttpResponse<String> registered = sendEmailCode(email, "REGISTER", ticket3);
        assertEquals(4108, PortalTestHttp.code(registered));

        // 未知邮箱找回密码：返回成功但不发信、不入库（防邮箱枚举）
        String unknown = uniqueEmail();
        String ticket4 = captchaTicketService.issue(IP, PortalTestHttp.DEFAULT_UA);
        HttpResponse<String> silent = sendEmailCode(unknown, "RESET_PASSWORD", ticket4);
        assertEquals(200, silent.statusCode(), silent.body());
        assertEquals(200, PortalTestHttp.code(silent));
        assertNull(sentCodes.get(unknown + "|RESET_PASSWORD"));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_email_code WHERE email = ?", Integer.class, unknown));

        // 邮件发送失败：4110 且不落库（避免占用重发配额）
        String failing = uniqueEmail();
        doThrow(new ApiException(ErrorCode.EMAIL_SEND_FAILED, "发送失败"))
                .when(mailService).sendVerificationCode(eq(failing), anyString(), anyString());
        String ticket5 = captchaTicketService.issue(IP, PortalTestHttp.DEFAULT_UA);
        HttpResponse<String> failed = sendEmailCode(failing, "REGISTER", ticket5);
        assertEquals(200, failed.statusCode(), failed.body());
        assertEquals(4110, PortalTestHttp.code(failed));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_email_code WHERE email = ?", Integer.class, failing));
    }

    private HttpResponse<String> sendEmailCode(String email, String purpose, String ticket)
            throws Exception {
        return PortalTestHttp.send(port, "POST", "/portal/v1/auth/email-code", null, """
                {"email":"%s","purpose":"%s","captchaTicket":"%s"}
                """.formatted(email, purpose, ticket));
    }

    private HttpResponse<String> registerUser(String email, String password) throws Exception {
        String code = emailCodeService.issueCode(email, PortalEmailCodeService.PURPOSE_REGISTER, IP);
        return PortalTestHttp.send(port, "POST", "/portal/v1/auth/register", null,
                registerBody(email, code, password));
    }

    private String registerBody(String email, String code, String password) {
        String codeJson = code == null ? "null" : "\"" + code + "\"";
        return """
                {"email":"%s","code":%s,"password":"%s","nickname":"%s"}
                """.formatted(email, codeJson, password, NICKNAME);
    }

    private HttpResponse<String> login(String email, String password, String ticket) throws Exception {
        String ticketJson = ticket == null ? "null" : "\"" + ticket + "\"";
        return PortalTestHttp.send(port, "POST", "/portal/v1/auth/login", null, """
                {"email":"%s","password":"%s","captchaTicket":%s}
                """.formatted(email, password, ticketJson));
    }

    private void cleanupData() {
        RedisTestSupport.flush();
        jdbcTemplate.update("DELETE FROM captcha_app WHERE owner_user_id IS NOT NULL");
        jdbcTemplate.update("DELETE FROM captcha_user");
        jdbcTemplate.update("DELETE FROM captcha_email_code");
        jdbcTemplate.update("DELETE FROM captcha_session");
        jdbcTemplate.update("DELETE FROM captcha_audit_log");
        appRegistry.reload();
    }

    private static String uniqueEmail() {
        return "portal-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10)
                + "@example.com";
    }
}
