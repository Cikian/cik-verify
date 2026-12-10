import { defineConfig } from 'tsup';

export default defineConfig({
  entry: {
    index: 'src/index.ts',
    vue3: 'src/vue3.ts',
    vue2: 'src/vue2.ts',
  },
  format: ['esm', 'cjs'],
  target: 'es2020',
  platform: 'browser',
  dts: true,
  sourcemap: false,
  clean: true,
  splitting: false,
  treeshake: true,
  // vue 只存在于类型/子入口中，绝不打包进产物。
  external: ['vue'],
  outExtension({ format }) {
    return { js: format === 'cjs' ? '.cjs' : '.js' };
  },
});
