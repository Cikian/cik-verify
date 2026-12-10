import { describe, expect, it } from 'vitest';
import {
  buildCanonical,
  createNonce,
  createTicketValue,
  hashUserAgent,
  hmacSha256Hex,
  pathWithSortedQuery,
  sha256Hex,
  signCanonical,
} from '../src/canonical.js';

// 与 Python hashlib/hmac 独立计算得出，跨语言共享测试向量。
const VECTOR = {
  secret: '0123456789abcdef0123456789abcdef',
  body: '{"type":"SLIDER"}',
  timestamp: '1792330000',
  nonce: '0123456789abcdef0123456789abcdef',
  bodySha: 'd711e6236fe6a9f1a89f25c090187d87cb721fd89c472455510a14021e9d55d4',
  canonical:
    'POST\n/v1/challenge\n1792330000\n0123456789abcdef0123456789abcdef\nd711e6236fe6a9f1a89f25c090187d87cb721fd89c472455510a14021e9d55d4',
  signature: 'be5eac9a8d34fc8dcda24d13d139d4c15ddab7555441c6b701311e72249f2d55',
  uaSha: '1066b48224bb188ceb955605f4fcff98893be2688d7e965afb04d36d17e7f0d7',
  emptySha: 'e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855',
};

describe('pathWithSortedQuery', () => {
  it('无 query 时原样返回', () => {
    expect(pathWithSortedQuery('/v1/challenge')).toBe('/v1/challenge');
    expect(pathWithSortedQuery('/v1/verify')).toBe('/v1/verify');
  });

  it('按参数名升序排序，保留参数原始编码', () => {
    expect(pathWithSortedQuery('/v1/challenge?type=SLIDER&app=ck-shop')).toBe(
      '/v1/challenge?app=ck-shop&type=SLIDER',
    );
    expect(pathWithSortedQuery('/x?b=2&a=1&c=%E4%B8%AD')).toBe('/x?a=1&b=2&c=%E4%B8%AD');
  });

  it('同名参数保持原始顺序（稳定排序）', () => {
    expect(pathWithSortedQuery('/x?b=1&a=2&b=3&a=4')).toBe('/x?a=2&a=4&b=1&b=3');
  });

  it('空 query / 空 path 处理', () => {
    expect(pathWithSortedQuery('/x?')).toBe('/x');
    expect(pathWithSortedQuery('')).toBe('/');
    expect(pathWithSortedQuery('/x?&&')).toBe('/x');
  });
});

describe('buildCanonical', () => {
  it('逐字节符合 服务接口文档-v1.md §2.1（固定测试向量）', () => {
    const canonical = buildCanonical({
      method: 'post',
      path: '/v1/challenge',
      timestamp: VECTOR.timestamp,
      nonce: VECTOR.nonce,
      rawBody: VECTOR.body,
    });
    expect(canonical).toBe(VECTOR.canonical);
    // 末尾没有换行
    expect(canonical.endsWith('\n')).toBe(false);
  });

  it('fixed secret/body 的 HMAC-SHA256 十六进制签名', () => {
    const canonical = buildCanonical({
      method: 'POST',
      path: '/v1/challenge',
      timestamp: VECTOR.timestamp,
      nonce: VECTOR.nonce,
      rawBody: VECTOR.body,
    });
    expect(hmacSha256Hex(VECTOR.secret, canonical)).toBe(VECTOR.signature);
    expect(signCanonical(VECTOR.secret, canonical)).toBe(VECTOR.signature);
    expect(VECTOR.signature).toMatch(/^[0-9a-f]{64}$/);
  });

  it('签名使用请求原始字节，而不是重新序列化的 JSON', () => {
    const withSpaces = '{"type": "SLIDER"}';
    const compact = '{"type":"SLIDER"}';
    expect(sha256Hex(withSpaces)).not.toBe(sha256Hex(compact));
    const a = buildCanonical({
      method: 'POST',
      path: '/v1/challenge',
      timestamp: 1,
      nonce: 'n',
      rawBody: withSpaces,
    });
    const b = buildCanonical({
      method: 'POST',
      path: '/v1/challenge',
      timestamp: 1,
      nonce: 'n',
      rawBody: Buffer.from(withSpaces, 'utf8'),
    });
    expect(a).toBe(b);
  });

  it('HMAC 符合 RFC 4231 测试向量', () => {
    expect(
      hmacSha256Hex('key', 'The quick brown fox jumps over the lazy dog'),
    ).toBe('f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8');
  });

  it('SHA256 空字符串', () => {
    expect(sha256Hex('')).toBe(VECTOR.emptySha);
  });

  it('UA hash 固定向量', () => {
    expect(hashUserAgent('Mozilla/5.0')).toBe(VECTOR.uaSha);
    expect(hashUserAgent(undefined)).toBe(VECTOR.emptySha);
    expect(hashUserAgent(null)).toBe(VECTOR.emptySha);
  });

  it('canonical 使用 path+query 排序后的值', () => {
    const canonical = buildCanonical({
      method: 'POST',
      path: '/v1/challenge?type=SLIDER',
      timestamp: '1',
      nonce: 'n',
      rawBody: '',
    });
    expect(canonical.split('\n')[1]).toBe('/v1/challenge?type=SLIDER');
  });
});

describe('随机值生成', () => {
  it('nonce 为 32 字符无横线 UUID，符合服务端正则', () => {
    const nonce = createNonce();
    expect(nonce).toHaveLength(32);
    expect(nonce).toMatch(/^[A-Za-z0-9_-]{8,64}$/);
    expect(nonce.includes('-')).toBe(false);
    expect(createNonce()).not.toBe(nonce);
  });

  it('ticket 为 32 字节 base64url（43 字符）', () => {
    const ticket = createTicketValue();
    expect(ticket).toHaveLength(43);
    expect(ticket).toMatch(/^[A-Za-z0-9_-]{43}$/);
    expect(Buffer.from(ticket, 'base64url')).toHaveLength(32);
    expect(createTicketValue()).not.toBe(ticket);
  });
});

// docs/接口文档/签名测试向量.md 官方共享向量：Java 服务端、Java SDK、Node SDK 必须逐字节一致。
describe('官方共享测试向量（docs/接口文档/签名测试向量.md）', () => {
  const secret = '0123456789abcdef0123456789abcdef';

  it('challenge 向量', () => {
    const canonical = buildCanonical({
      method: 'POST',
      path: '/v1/challenge',
      timestamp: '1792330000',
      nonce: '9f1c2a7b4e6d8c0a',
      rawBody: '{"type":"SLIDER"}',
    });
    expect(canonical).toBe(
      'POST\n/v1/challenge\n1792330000\n9f1c2a7b4e6d8c0a\n' +
        'd711e6236fe6a9f1a89f25c090187d87cb721fd89c472455510a14021e9d55d4',
    );
    expect(signCanonical(secret, canonical)).toBe(
      '527c4c383f905443a94b9dcb25858e25bbfd77efa2ffb65b13f257435c913add',
    );
  });

  it('verify 向量', () => {
    const body =
      '{"id":"demo-app_0123456789abcdef0123456789abcdef","data":' +
      '{"bgImageWidth":600,"bgImageHeight":360,"templateImageWidth":110,"templateImageHeight":110,' +
      '"startTime":1792330000000,"stopTime":1792330002400,"left":0,"top":0,' +
      '"trackList":[{"x":0.0,"y":0.0,"t":0,"type":"MOVE"}],"data":null}}';
    const canonical = buildCanonical({
      method: 'POST',
      path: '/v1/verify',
      timestamp: '1792330001',
      nonce: '9f1c2a7b4e6d8c0b',
      rawBody: body,
    });
    expect(signCanonical(secret, canonical)).toBe(
      '47c5d5113598c25d25133e3df9a8923eb616ed398622e5e3410a6af1437d927d',
    );
  });
});
