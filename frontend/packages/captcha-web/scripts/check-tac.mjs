#!/usr/bin/env node
/**
 * 发布前检查：确保 @cikian/captcha-web 里是生产压缩后的 tac 资源，
 * 不包含前端源码/开发构建/sourceMap，避免下游拿到可随意修改的源码。
 */
import { existsSync, readFileSync, statSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, '..');
const tacJs = join(root, 'tac/js/tac.js');
const tacCss = join(root, 'tac/css/tac.css');

for (const file of [tacJs, tacCss]) {
  if (!existsSync(file)) {
    console.error(`[check-tac] 缺少生产资源：${file}`);
    process.exit(1);
  }
}
if (statSync(tacJs).size < 10_000) {
  console.error('[check-tac] tac.js 过小，疑似未使用生产构建');
  process.exit(1);
}
const js = readFileSync(tacJs, 'utf8');
if (js.includes('sourceMappingURL')) {
  console.error('[check-tac] tac.js 包含 sourceMappingURL，禁止发布');
  process.exit(1);
}
if (/\bconsole\.(log|debug)\(/.test(js)) {
  console.error('[check-tac] tac.js 仍包含 console 调试语句，请使用 buildprod');
  process.exit(1);
}

console.log('[check-tac] 生产资源检查通过（压缩、无 sourceMap、无 console 调试）');
