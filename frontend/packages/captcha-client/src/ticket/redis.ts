import { CaptchaClientError, CaptchaErrorCode } from '../errors.js';
import type { TicketRecord, TicketStore } from '../types.js';

/**
 * 原子消费脚本：GET + DEL（兼容 Redis 3.0，**不使用** GETDEL）。
 *
 * 返回值为票据 JSON 字符串；key 不存在时返回 nil。
 * 一旦 key 存在，无论后续 JSON/绑定校验是否通过都已经删除（防重放/防爆破）。
 */
export const CONSUME_TICKET_LUA = `
local value = redis.call('GET', KEYS[1])
if not value then
  return nil
end
redis.call('DEL', KEYS[1])
return value
`.trim();

/** 适配 ioredis / node-redis 等客户端的最小接口。 */
export interface RedisLike {
  set(key: string, value: string, mode: 'EX', ttlSeconds: number): Promise<unknown>;
  eval(script: string, numKeys: number, ...args: Array<string | number | Buffer>): Promise<unknown>;
  quit?(): Promise<unknown>;
  disconnect?(): void;
}

export interface RedisTicketStoreOptions {
  /** 注入已连接好的 Redis 客户端（推荐）；注意 `close()` 会对其执行 `quit()`/`disconnect()`。 */
  client?: RedisLike;
  /** 未注入 client 时，用该 URL 创建 ioredis 连接。 */
  url?: string;
  /** 未注入 client 时，传给 ioredis 的选项。 */
  redisOptions?: Record<string, unknown>;
  /** 静态导入失败时的错误信息使用方，默认 console。 */
  logger?: Pick<Console, 'warn'>;
}

/**
 * Redis 票据存储（生产推荐）。
 *
 * - value：`{"ip":"...","uaHash":"...","createdAt":123}`；
 * - 写入：`SET key value EX ttl`（Redis 3.0 兼容）；
 * - 消费：Lua `GET` + `DEL`，原子且一次性；
 * - ioredis 是 optional peer dependency，仅在 `create()` 未注入 client 时动态导入。
 */
export class RedisTicketStore implements TicketStore {
  readonly kind = 'redis';

  private readonly client: RedisLike;

  constructor(client: RedisLike) {
    if (!client || typeof client.set !== 'function' || typeof client.eval !== 'function') {
      throw new TypeError('[captcha-client] RedisTicketStore 需要一个实现了 set/eval 的 Redis 客户端');
    }
    this.client = client;
  }

  /**
   * 创建 RedisTicketStore。
   *
   * - 传入 `client`：直接复用该连接；`close()` 会调用其 `quit()`（无 `quit()` 时调用 `disconnect()`）；
   * - 传入 `url`：动态 `import('ioredis')` 创建连接，`close()` 同样执行 `quit()`。
   */
  static async create(options: RedisTicketStoreOptions = {}): Promise<RedisTicketStore> {
    if (options.client) {
      return new RedisTicketStore(options.client);
    }
    const moduleName = 'ioredis';
    let mod: unknown;
    try {
      // 变量 specifier，避免打包器静态解析 / CJS 强依赖。
      mod = await import(moduleName);
    } catch (error) {
      throw new CaptchaClientError(
        '未安装 ioredis：请执行 `pnpm add ioredis`（RedisTicketStore 的 optional peer dependency），或改为注入已有 Redis 客户端',
        { code: CaptchaErrorCode.INTERNAL, httpStatus: 0, cause: error },
      );
    }
    const moduleRecord = mod as { default?: unknown; Redis?: unknown };
    const RedisConstructor = (moduleRecord.default ?? moduleRecord.Redis ?? mod) as
      | (new (urlOrOptions?: unknown, options?: unknown) => RedisLike)
      | undefined;
    if (typeof RedisConstructor !== 'function') {
      throw new CaptchaClientError('ioredis 模块结构不符合预期', {
        code: CaptchaErrorCode.INTERNAL,
        httpStatus: 0,
      });
    }
    const created =
      options.url !== undefined
        ? new RedisConstructor(options.url, options.redisOptions)
        : new RedisConstructor(options.redisOptions);
    return new RedisTicketStore(created);
  }

  async save(key: string, record: TicketRecord, ttlSeconds: number): Promise<void> {
    if (!Number.isFinite(ttlSeconds) || ttlSeconds <= 0) {
      throw new RangeError('[captcha-client] ticket TTL 必须为正数秒');
    }
    const value = JSON.stringify({
      ip: record.ip,
      uaHash: record.uaHash,
      createdAt: record.createdAt,
    });
    const result = await this.client.set(key, value, 'EX', Math.max(1, Math.floor(ttlSeconds)));
    if (result !== 'OK' && result !== true) {
      throw new Error('[captcha-client] 写入 ticket 失败');
    }
  }

  async consume(key: string): Promise<TicketRecord | null> {
    const raw = await this.client.eval(CONSUME_TICKET_LUA, 1, key);
    if (raw === null || raw === undefined) {
      return null;
    }
    const text = typeof raw === 'string' ? raw : Buffer.isBuffer(raw) ? raw.toString('utf8') : String(raw);
    const parsed = parseTicketRecord(text);
    return parsed;
  }

  async close(): Promise<void> {
    if (typeof this.client.quit === 'function') {
      await this.client.quit();
    } else if (typeof this.client.disconnect === 'function') {
      this.client.disconnect();
    }
  }
}

function parseTicketRecord(text: string): TicketRecord | null {
  let parsed: unknown;
  try {
    parsed = JSON.parse(text);
  } catch {
    return null;
  }
  if (typeof parsed !== 'object' || parsed === null) {
    return null;
  }
  const record = parsed as Partial<TicketRecord>;
  if (typeof record.ip !== 'string' || typeof record.uaHash !== 'string' || typeof record.createdAt !== 'number') {
    return null;
  }
  return { ip: record.ip, uaHash: record.uaHash, createdAt: record.createdAt };
}
