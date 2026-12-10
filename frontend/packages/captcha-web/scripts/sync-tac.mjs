#!/usr/bin/env node
/**
 * 将 captcha-web-sdk 的生产构建同步进 @cikian/captcha-web。
 *
 * 约束：对外发布包只包含编译压缩后的 tac 资源，不包含前端源码。
 * 用法：先 `cd frontend/internal/captcha-web-sdk && npm run buildprod`，再执行本脚本。
 */
import { copyFileSync, existsSync, mkdirSync, readFileSync, rmSync, statSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const packageRoot = resolve(here, '..');
const source = resolve(packageRoot, '../../internal/captcha-web-sdk/dist/tac');
const target = resolve(packageRoot, 'tac');

if (!existsSync(source)) {
  console.error(`[sync-tac] 未找到生产构建目录：${source}`);
  console.error('[sync-tac] 请先执行：cd frontend/internal/captcha-web-sdk && npm run buildprod');
  process.exit(1);
}

const minified = join(source, 'js/tac.min.js');
if (!existsSync(minified)) {
  console.error(`[sync-tac] 未找到 ${minified}，生产构建可能失败`);
  process.exit(1);
}
if (statSync(minified).size < 10_000) {
  console.error('[sync-tac] tac.min.js 过小，疑似构建异常');
  process.exit(1);
}

rmSync(target, { recursive: true, force: true });
mkdirSync(join(target, 'js'), { recursive: true });
mkdirSync(join(target, 'css'), { recursive: true });
mkdirSync(join(target, 'images'), { recursive: true });

copyFileSync(minified, join(target, 'js/tac.js'));
copyFileSync(join(source, 'css/tac.css'), join(target, 'css/tac.css'));
for (const image of ['dun.jpeg', 'icon.png']) {
  const from = join(source, 'images', image);
  if (existsSync(from)) {
    copyFileSync(from, join(target, 'images', image));
  }
}

const content = readFileSync(join(target, 'js/tac.js'), 'utf8');
if (content.includes('sourceMappingURL')) {
  rmSync(join(target, 'js/tac.js'));
  console.error('[sync-tac] 生产资源包含 sourceMappingURL，已拒绝；请检查 webpack 配置');
  process.exit(1);
}

console.log(`[sync-tac] 已写入生产资源：${target}`);
