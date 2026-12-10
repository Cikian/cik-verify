import { defineConfig } from 'tsup';

export default defineConfig({
  entry: ['src/index.ts'],
  format: ['esm', 'cjs'],
  target: 'node18',
  platform: 'node',
  dts: true,
  sourcemap: false,
  clean: true,
  splitting: false,
  treeshake: true,
  // ioredis 是 optional peer dependency，运行期通过动态 import 加载，
  // 绝不能被打进产物，也不能成为 CJS 的静态 require。
  external: ['ioredis'],
  outExtension({ format }) {
    return { js: format === 'cjs' ? '.cjs' : '.js' };
  },
});
