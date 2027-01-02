/**
 * 把 vite build 产物内联成单个可离线打开的 HTML（dist-single/index.html）。
 * 便于直接用 file:// 打开或发给他人预览（无跨域 / 无本地服务器依赖）。
 */
import { readFileSync, writeFileSync, mkdirSync, readdirSync, existsSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const dist = join(root, 'dist');
const assets = join(dist, 'assets');

if (!existsSync(join(dist, 'index.html'))) {
  console.error('dist/index.html 不存在，请先运行 vite build');
  process.exit(1);
}

let html = readFileSync(join(dist, 'index.html'), 'utf8');
const files = readdirSync(assets);
const jsFile = files.find((f) => f.endsWith('.js'));
const cssFile = files.find((f) => f.endsWith('.css'));
if (!jsFile) {
  console.error('未找到构建后的 JS 产物');
  process.exit(1);
}

const js = readFileSync(join(assets, jsFile), 'utf8').replace(/<\/script>/gi, '<\\/script>');
const css = cssFile ? readFileSync(join(assets, cssFile), 'utf8') : '';

// 去掉 modulepreload 预加载标签（内联后不需要）
html = html.replace(/<link[^>]+rel="modulepreload"[^>]*>\s*/gi, '');
// 内联 CSS
html = html.replace(
  /<link[^>]+rel="stylesheet"[^>]*href="[^"]+\.css"[^>]*>/i,
  () => `<style>\n${css}\n</style>`,
);
// 内联 JS
html = html.replace(
  /<script[^>]+type="module"[^>]+src="[^"]+\.js"[^>]*>\s*<\/script>/i,
  () => `<script type="module">\n${js}\n</script>`,
);
// 若仍有遗留的 ./assets 引用，提示失败
if (/\.\/assets\//.test(html)) {
  console.error('内联失败：HTML 中仍存在 ./assets/ 引用');
  process.exit(1);
}

const outDir = join(root, 'dist-single');
mkdirSync(outDir, { recursive: true });
writeFileSync(join(outDir, 'index.html'), html, 'utf8');
const kb = (Buffer.byteLength(html, 'utf8') / 1024).toFixed(1);
console.log(`已生成单文件验证页：dist-single/index.html (${kb} KB)`);
