import { describe, expect, it, vi } from 'vitest';
import {
  CONSUME_TICKET_LUA,
  RedisTicketStore,
  type RedisLike,
} from '../src/ticket/redis.js';

class FakeRedis implements RedisLike {
  readonly data = new Map<string, string>();
  readonly setCalls: Array<{ key: string; value: string; mode: string; ttl: number }> = [];
  readonly evalCalls: Array<{ script: string; numKeys: number; args: Array<string | number | Buffer> }> = [];
  quitCalled = false;

  async set(key: string, value: string, mode: 'EX', ttlSeconds: number): Promise<unknown> {
    this.setCalls.push({ key, value, mode, ttl: ttlSeconds });
    this.data.set(key, value);
    return 'OK';
  }

  async eval(
    script: string,
    numKeys: number,
    ...args: Array<string | number | Buffer>
  ): Promise<unknown> {
    this.evalCalls.push({ script, numKeys, args });
    const key = String(args[0]);
    const value = this.data.get(key);
    if (value === undefined) {
      return null;
    }
    this.data.delete(key);
    return value;
  }

  async quit(): Promise<unknown> {
    this.quitCalled = true;
    return 'OK';
  }
}

describe('RedisTicketStore', () => {
  it('Lua 使用 GET+DEL，且不包含 GETDEL（兼容 Redis 3.0）', () => {
    expect(CONSUME_TICKET_LUA).toContain("redis.call('GET'");
    expect(CONSUME_TICKET_LUA).toContain("redis.call('DEL'");
    expect(CONSUME_TICKET_LUA.toUpperCase()).not.toContain('GETDEL');
  });

  it('save 使用 SET key value EX ttl，value 为约定 JSON', async () => {
    const redis = new FakeRedis();
    const store = new RedisTicketStore(redis);
    await store.save('captcha:ticket:ck-shop:abc', { ip: '1.2.3.4', uaHash: 'hash', createdAt: 42 }, 120);
    expect(redis.setCalls).toHaveLength(1);
    expect(redis.setCalls[0]).toEqual({
      key: 'captcha:ticket:ck-shop:abc',
      value: JSON.stringify({ ip: '1.2.3.4', uaHash: 'hash', createdAt: 42 }),
      mode: 'EX',
      ttl: 120,
    });
  });

  it('consume 原子读取并删除，第二次返回 null', async () => {
    const redis = new FakeRedis();
    const store = new RedisTicketStore(redis);
    const record = { ip: '1.2.3.4', uaHash: 'hash', createdAt: 42 };
    await store.save('k', record, 120);
    expect(await store.consume('k')).toEqual(record);
    expect(await store.consume('k')).toBeNull();
    expect(redis.evalCalls).toHaveLength(2);
    expect(redis.evalCalls[0]).toMatchObject({ script: CONSUME_TICKET_LUA, numKeys: 1 });
  });

  it('value 损坏时返回 null（且票据已被删除）', async () => {
    const redis = new FakeRedis();
    const store = new RedisTicketStore(redis);
    redis.data.set('k', 'not-json');
    expect(await store.consume('k')).toBeNull();
    expect(redis.data.has('k')).toBe(false);
  });

  it('close 调用 quit', async () => {
    const redis = new FakeRedis();
    const store = new RedisTicketStore(redis);
    await store.close();
    expect(redis.quitCalled).toBe(true);
  });

  it('可注入 ioredis 客户端；构造时校验能力', async () => {
    const redis = new FakeRedis();
    const store = await RedisTicketStore.create({ client: redis });
    expect(store.kind).toBe('redis');
    expect(() => new RedisTicketStore({} as unknown as RedisLike)).toThrow(TypeError);
  });

  it('TTL 非正数拒绝写入', async () => {
    const store = new RedisTicketStore(new FakeRedis());
    await expect(store.save('k', { ip: '', uaHash: '', createdAt: 0 }, 0)).rejects.toBeInstanceOf(
      RangeError,
    );
  });

  it('set 返回非 OK 时抛错', async () => {
    const redis = new FakeRedis();
    redis.set = vi.fn(async () => null) as unknown as FakeRedis['set'];
    const store = new RedisTicketStore(redis);
    await expect(store.save('k', { ip: '', uaHash: '', createdAt: 0 }, 10)).rejects.toThrow(
      /写入 ticket 失败/,
    );
  });
});
