import type { TicketRecord, TicketStore } from '../types.js';

const WARNING_MESSAGE =
  '[captcha-client] WARNING: 正在使用 MemoryTicketStore（进程内内存）。它仅适用于本地开发/单元测试，' +
  '多实例、重启、Serverless 环境下票据会丢失且无法共享；生产环境请使用 RedisTicketStore。';

let hasWarned = false;

export interface MemoryTicketStoreOptions {
  /** 注入时钟（毫秒），便于测试过期逻辑。 */
  now?: () => number;
  /** 是否打印开发警告，默认 true（每个进程只打印一次）。 */
  warn?: boolean;
  /** 过期记录清理间隔（毫秒），默认 30_000；传 0 关闭定时清理。 */
  cleanupIntervalMillis?: number;
  /** 警告输出目标，默认 console。 */
  logger?: Pick<Console, 'warn'>;
}

interface MemoryEntry {
  record: TicketRecord;
  expiresAt: number;
}

/**
 * 内存票据存储（**仅开发用**）。
 *
 * - 构造时打印一次 warning；
 * - `consume()` 先删除再校验过期时间，语义与 Redis Lua 的 GET+DEL 一致，防重放。
 */
export class MemoryTicketStore implements TicketStore {
  readonly kind = 'memory';

  private readonly records = new Map<string, MemoryEntry>();
  private readonly now: () => number;
  private readonly cleanupTimer?: ReturnType<typeof setInterval>;

  constructor(options: MemoryTicketStoreOptions = {}) {
    this.now = options.now ?? Date.now;
    const logger = options.logger ?? console;
    if (options.warn !== false && !hasWarned) {
      hasWarned = true;
      logger.warn(WARNING_MESSAGE);
    }
    const cleanupIntervalMillis = options.cleanupIntervalMillis ?? 30_000;
    if (cleanupIntervalMillis > 0) {
      this.cleanupTimer = setInterval(() => this.sweep(), cleanupIntervalMillis);
      // 不阻塞进程退出（Node 环境）。
      const timer = this.cleanupTimer as unknown as { unref?: () => void };
      timer.unref?.();
    }
  }

  async save(key: string, record: TicketRecord, ttlSeconds: number): Promise<void> {
    if (!Number.isFinite(ttlSeconds) || ttlSeconds <= 0) {
      throw new RangeError('[captcha-client] ticket TTL 必须为正数秒');
    }
    this.records.set(key, {
      record: { ip: record.ip, uaHash: record.uaHash, createdAt: record.createdAt },
      expiresAt: this.now() + Math.floor(ttlSeconds * 1000),
    });
  }

  async consume(key: string): Promise<TicketRecord | null> {
    const entry = this.records.get(key);
    if (!entry) {
      return null;
    }
    // 先删后判，保证「一次性」：即使已过期也不会被重复读取。
    this.records.delete(key);
    if (entry.expiresAt <= this.now()) {
      return null;
    }
    return { ...entry.record };
  }

  /** 当前未清理的记录数（测试/诊断用，不包含已过期但未清理的记录）。 */
  get size(): number {
    return this.records.size;
  }

  /** 清空所有票据（测试用）。 */
  clear(): void {
    this.records.clear();
  }

  /** 停止定时清理（测试/进程退出时调用）。 */
  close(): Promise<void> {
    if (this.cleanupTimer) {
      clearInterval(this.cleanupTimer);
    }
    this.records.clear();
    return Promise.resolve();
  }

  private sweep(): void {
    const now = this.now();
    for (const [key, entry] of this.records) {
      if (entry.expiresAt <= now) {
        this.records.delete(key);
      }
    }
  }
}
