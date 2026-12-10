package cn.cikian.captcha.server.resource;

/**
 * <p>
 * 已保存资源的位置信息
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public record StoredObject(String location, String publicUrl, String objectKey) {
}
