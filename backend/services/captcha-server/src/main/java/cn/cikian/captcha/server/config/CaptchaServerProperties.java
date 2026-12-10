package cn.cikian.captcha.server.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * <p>
 * 验证码服务端配置
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "captcha-server")
public class CaptchaServerProperties {

    /** 允许的时间戳偏差（秒） */
    private long timestampWindowSeconds = 300;
    /** nonce 防重放保留时间（秒） */
    private long nonceTtlSeconds = 600;
    /** 请求体上限（字节） */
    private int maxBodyBytes = 262144;
    /** 单次校验轨迹点上限 */
    private int maxTrackPoints = 2000;
    /** 验证码 ID 最大长度 */
    private int maxIdLength = 128;
    /** 最多加载的应用数 */
    private int maxApps = 1000;
    /** 可信代理 CIDR 列表；为空表示不信任任何代理头 */
    private List<String> trustedProxies = new ArrayList<>();
    /** 资源存储配置 */
    private ResourceStorage resourceStorage = new ResourceStorage();
    /** 对象存储配置 */
    private Oss oss = new Oss();
    /** 管理面配置 */
    private Admin admin = new Admin();

    /**
     * <p>
     * 资源存储：本地目录与上传限制
     * </p>
     */
    @Getter
    @Setter
    public static class ResourceStorage {
        /** 本地上传目录（绝对路径或相对工作目录） */
        private String localDir = "./data/resources";
        /** 单张图片大小上限（字节） */
        private long maxUploadBytes = 5 * 1024 * 1024L;
        /** 处理后的最大宽度；超过则等比缩小 */
        private int maxWidth = 960;
        /** 处理后的最大高度；超过则等比缩小 */
        private int maxHeight = 576;
        /** 无透明通道图片转 JPEG 的质量，0.1~1.0 */
        private float jpegQuality = 0.82f;
        /** 原图像素上限，防止超大图耗尽内存 */
        private long maxPixels = 40_000_000L;
    }

    /**
     * <p>
     * 又拍云对象存储配置；仅当 storageType=OSS 时使用
     * </p>
     */
    @Getter
    @Setter
    public static class Oss {
        private boolean enabled = false;
        private String provider = "UPYUN";
        private String endpoint = "";
        private String bucket = "";
        private String accessKey = "";
        private String secretKey = "";
        private String urlPrefix = "";
        private String objectDirPrefix = "ck-captcha";
    }

    /**
     * <p>
     * 管理面配置：默认关闭，开启后独立端口 + 用户名密码登录 + IP 白名单；
     * token 保留用于自动化脚本/兼容旧部署（管理端 UI 使用用户名密码登录）
     * </p>
     */
    @Getter
    @Setter
    public static class Admin {
        private boolean enabled = false;
        private int port = 8089;
        private String bindAddress = "127.0.0.1";
        /** 兼容旧部署/自动化脚本的静态 Admin Token；管理端 UI 不再使用 */
        private String token = "";
        /** 管理端登录用户名（配置后管理端 UI 使用用户名密码登录） */
        private String username = "";
        /** 管理端登录密码（仅从环境变量注入，勿写入仓库） */
        private String password = "";
        /** 登录会话有效期（小时） */
        private int sessionTtlHours = 12;
        /** 连续登录失败多少次后临时锁定 */
        private int loginMaxAttempts = 5;
        /** 登录失败锁定时长（分钟） */
        private int loginLockMinutes = 15;
        private List<String> allowedIps = new ArrayList<>();
        /** 开启后若 allowedIps 为空则拒绝启动（生产建议开启） */
        private boolean requireIpAllowlist = false;
    }
}
