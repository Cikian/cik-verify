/**
 * @cikian/captcha-client 公共类型。
 *
 * 严格对齐 docs/接口文档/服务接口文档-v1.md（服务端契约）与 docs/接口文档/SDK契约文档-v1.md（SDK 契约）。
 */

/** captcha 服务支持的验证码类型。 */
export type CaptchaType = 'SLIDER' | 'ROTATE' | 'CONCAT' | 'WORD_IMAGE_CLICK' | 'POW';

/** captcha 服务的统一响应结构：`{ code, msg, data }`。 */
export interface ApiResponse<T = unknown> {
  code: number;
  msg: string;
  data: T;
}

/** `POST /v1/challenge` 成功时的 data。 */
export interface ChallengeData {
  /** 服务端注入的 challenge id：`{appId}_{uuid32}`。 */
  id: string;
  type: CaptchaType | string;
  backgroundImage?: string;
  templateImage?: string;
  backgroundImageWidth?: number;
  backgroundImageHeight?: number;
  templateImageWidth?: number;
  templateImageHeight?: number;
  data?: unknown;
  [key: string]: unknown;
}

/** 票据记录（存放在下游项目自己的 Redis / 内存中）。 */
export interface TicketRecord {
  /** 签发时的客户端 IP（已规范化）。 */
  ip: string;
  /** `sha256(userAgent)` 的小写 hex；UA 不可用时为 `sha256('')`。 */
  uaHash: string;
  /** 签发时间（毫秒时间戳）。 */
  createdAt: number;
}

/** 消费/签发票据时传入的请求上下文。 */
export interface TicketContext {
  /** 客户端 IP；建议由服务端可信来源获取（不要直接信任 X-Forwarded-For）。 */
  ip?: string;
  /** 客户端 User-Agent。 */
  userAgent?: string;
}

/**
 * 票据存储抽象。生产环境使用 {@link RedisTicketStore}，本地开发可用
 * {@link MemoryTicketStore}。
 *
 * 注意：`consume(key)` 必须是**原子**的「读取并删除」，且无论票据是否有效，
 * 一旦被读取就必须失效（防重放）。实现可以返回 `null` 表示不存在/已过期。
 */
export interface TicketStore {
  /** 存储类型标识，仅用于诊断/日志（不包含敏感信息）。 */
  readonly kind: string;
  /** 写入票据记录，`ttlSeconds` 秒后过期。 */
  save(key: string, record: TicketRecord, ttlSeconds: number): Promise<void>;
  /** 原子读取并删除票据记录。 */
  consume(key: string): Promise<TicketRecord | null>;
  /** 可选：释放底层连接（Redis）。 */
  close?(): Promise<void>;
}

/** client 配置。字段与 Java SDK 的 `ck.captcha.*` 对齐。 */
export interface CaptchaClientOptions {
  /**
   * captcha 服务地址（下游项目不可信网络外的服务端）。
   *
   * 支持两种写法：
   * - `https://captcha.example.com`（SDK 自动拼接 `/v1/...`）
   * - `https://captcha.example.com/v1`（已带版本前缀时直接拼接 `/challenge`）
   */
  serviceUrl: string;
  /** 应用 ID，`^[a-z0-9][a-z0-9_-]{2,31}$`。 */
  appId: string;
  /** 应用密钥，至少 32 个字符。**禁止**写入日志/客户端代码。 */
  appSecret: string;
  /** HTTP 超时，默认 3000ms。 */
  timeoutMillis?: number;
  /** ticket 有效期（秒），默认 120。 */
  ticketTtlSeconds?: number;
  /** 票据存储；默认 {@link MemoryTicketStore}（仅开发，构造时打印警告）。 */
  ticketStore?: TicketStore;
  /** 是否绑定 User-Agent，默认 true。IP 绑定始终开启。 */
  ticketBindUa?: boolean;
  /** 票据 key 前缀，默认 `captcha:ticket`，最终 key：`{prefix}:{appId}:{ticket}`。 */
  ticketKeyPrefix?: string;
  /** 注入 fetch（测试/自定义 HTTP 客户端）；默认使用全局 fetch。 */
  fetch?: typeof fetch;
  /** 注入时钟（毫秒）；默认 `Date.now`。 */
  now?: () => number;
  /** 注入 nonce 生成器；默认 `randomUUID()` 去掉横线（32 字符）。 */
  nonceFactory?: () => string;
}

/** challenge 调用可选上下文。 */
export interface ChallengeCallOptions {
  /** 客户端 IP，仅用于服务端日志/风控，不参与配额。 */
  clientIp?: string;
}

/** 适配器公共配置。 */
export interface AdapterBaseOptions {
  /** 已构造好的 client。 */
  client: BaseCaptchaClient;
  /** 浏览器访问的 challenge 路径，默认 `/api/captcha/challenge`。 */
  challengePath?: string;
  /** 浏览器访问的 verify 路径，默认 `/api/captcha/verify`。 */
  verifyPath?: string;
  /** 从请求中提取客户端 IP；默认使用 socket 地址（不信任 X-Forwarded-For）。 */
  getClientIp?: (request: unknown) => string | undefined;
  /** 从请求中提取 User-Agent；默认读取请求头。 */
  getUserAgent?: (request: unknown) => string | undefined;
  /** 请求体上限（字节），默认 256 KB，与 服务接口文档-v1.md 一致。 */
  maxBodyBytes?: number;
  /** 错误回调（仅用于观测，切勿打印 body/secret/track）。 */
  onError?: (error: unknown) => void;
}

/**
 * 适配器依赖的最小 client 接口，便于测试注入 fake client。
 * `CaptchaClient` 实现了该接口。
 */
export interface BaseCaptchaClient {
  challenge(type?: string, options?: ChallengeCallOptions): Promise<ApiResponse<ChallengeData>>;
  verify(id: string, data: unknown): Promise<ApiResponse<null>>;
  issueTicket(context?: TicketContext): Promise<string>;
}
