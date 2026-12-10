package cn.cikian.captcha.server.portal.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * <p>
 * 邮箱验证码生成与摘要：6 位数字 + HMAC-SHA256(email|purpose|code, secret)，
 * 数据库只保存摘要；比较使用常量时间
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class PortalEmailCodeHasher {

    private static final String ALGORITHM = "HmacSHA256";
    private static final String SEPARATOR = "\n";
    private static final int CODE_BOUND = 1_000_000;
    private static final HexFormat HEX = HexFormat.of();

    private PortalEmailCodeHasher() {
    }

    /**
     * 生成 6 位数字验证码（SecureRandom，允许前导零）
     */
    public static String generateCode(SecureRandom random) {
        return String.format("%06d", random.nextInt(CODE_BOUND));
    }

    public static String hash(String secret, String email, String purpose, String code) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("portal.email-code.secret 未配置");
        }
        if (email == null || purpose == null || code == null) {
            throw new IllegalArgumentException("验证码摘要入参不能为空");
        }
        String payload = email + SEPARATOR + purpose + SEPARATOR + code;
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            return HEX.formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("验证码摘要算法不可用", e);
        } catch (java.security.InvalidKeyException e) {
            throw new IllegalStateException("验证码摘要密钥非法", e);
        }
    }

    public static boolean matches(String secret, String email, String purpose, String code,
                                  String expectedHash) {
        if (expectedHash == null) {
            return false;
        }
        String actual = hash(secret, email, purpose, code);
        return MessageDigest.isEqual(actual.getBytes(StandardCharsets.US_ASCII),
                expectedHash.getBytes(StandardCharsets.US_ASCII));
    }
}
