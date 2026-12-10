package cn.cikian.captcha.server.web;

import java.util.List;

/**
 * <p>
 * 管理面批量上传视图：严格按提交顺序返回每个文件的处理结果
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class AdminResourceViews {

    private AdminResourceViews() {
    }

    public record BatchError(int code, String msg) {
    }

    public record BatchItem(String fileName, boolean success, AdminViews.Resource resource,
                            BatchError error) {
    }

    public record BatchResult(int successCount, int failureCount, List<BatchItem> results) {
    }
}
