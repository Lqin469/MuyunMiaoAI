import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// base './' 让构建产物可用相对路径加载（也便于后续内联成单文件 HTML）
export default defineConfig({
  base: './',
  plugins: [react()],
  build: {
    target: 'es2020',
    cssCodeSplit: false,
    assetsInlineLimit: 100_000_000,
  },
});
