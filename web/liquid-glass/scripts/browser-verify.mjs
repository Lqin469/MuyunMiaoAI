/**
 * 可选的真浏览器验证脚本（无头 Chrome + CDP，无额外依赖）：
 *   node scripts/browser-verify.mjs
 * 输出：.verify/*.png 截图 + 控制台检查结果（WebGL2 是否可用、三层结构数量、Tab 切换、Metaball 悬停融合）。
 * 需要本机安装 Chrome（可用环境变量 CHROME_PATH 覆盖）。
 */
import { spawn } from 'node:child_process';
import { mkdirSync, writeFileSync } from 'node:fs';
import { setTimeout as sleep } from 'node:timers/promises';
import { join, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const CHROME = process.env.CHROME_PATH || 'C:/Program Files/Google/Chrome/Application/chrome.exe';
const url = 'file:///' + join(root, 'dist-single/index.html').replace(/\\/g, '/');
const outDir = join(root, '.verify');
mkdirSync(outDir, { recursive: true });

const port = 9333;
const chrome = spawn(
  CHROME,
  [
    '--headless=new',
    `--remote-debugging-port=${port}`,
    `--user-data-dir=${join(outDir, 'profile')}`,
    '--use-angle=swiftshader',
    '--enable-unsafe-swiftshader',
    '--ignore-gpu-blocklist',
    '--hide-scrollbars',
    '--window-size=1280,1040',
    '--no-first-run',
    '--no-default-browser-check',
    'about:blank',
  ],
  { stdio: 'ignore' },
);

const cleanup = () => {
  try {
    chrome.kill();
  } catch {
    /* ignore */
  }
};
process.on('exit', cleanup);

async function waitForDebugger() {
  for (let i = 0; i < 60; i++) {
    try {
      const r = await fetch(`http://127.0.0.1:${port}/json/version`);
      if (r.ok) return;
    } catch {
      /* retry */
    }
    await sleep(250);
  }
  throw new Error('Chrome remote debugging port not ready');
}

await waitForDebugger();
const target = await (
  await fetch(`http://127.0.0.1:${port}/json/new?${encodeURIComponent(url)}`, { method: 'PUT' })
).json();

const ws = new WebSocket(target.webSocketDebuggerUrl);
await new Promise((resolve, reject) => {
  ws.addEventListener('open', resolve, { once: true });
  ws.addEventListener('error', reject, { once: true });
});

let nextId = 1;
const pending = new Map();
const errors = [];
ws.addEventListener('message', (event) => {
  const msg = JSON.parse(event.data);
  if (msg.id && pending.has(msg.id)) {
    const { resolve, reject } = pending.get(msg.id);
    pending.delete(msg.id);
    if (msg.error) reject(new Error(JSON.stringify(msg.error)));
    else resolve(msg.result);
    return;
  }
  if (msg.method === 'Runtime.exceptionThrown') {
    errors.push('EXCEPTION: ' + (msg.params.exceptionDetails?.text ?? 'unknown'));
  }
  if (msg.method === 'Runtime.consoleAPICalled' && msg.params.type === 'error') {
    errors.push('CONSOLE ERROR: ' + msg.params.args.map((a) => a.value ?? a.description).join(' '));
  }
  if (msg.method === 'Log.entryAdded' && msg.params.entry.level === 'error') {
    errors.push('LOG ERROR: ' + msg.params.entry.text);
  }
});

function send(method, params = {}) {
  const id = nextId++;
  return new Promise((resolve, reject) => {
    pending.set(id, { resolve, reject });
    ws.send(JSON.stringify({ id, method, params }));
  });
}

async function evaluate(expression) {
  const res = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true });
  if (res.exceptionDetails) throw new Error('evaluate failed: ' + res.exceptionDetails.text);
  return res.result.value;
}

async function shot(name, clip) {
  const params = { format: 'png' };
  if (clip) params.clip = { x: clip.x, y: clip.y, width: clip.width, height: clip.height, scale: 1 };
  else params.captureBeyondViewport = false;
  const res = await send('Page.captureScreenshot', params);
  writeFileSync(join(outDir, name), Buffer.from(res.data, 'base64'));
}

await send('Page.enable');
await send('Runtime.enable');
await send('Log.enable');
await send('Emulation.setDeviceMetricsOverride', {
  width: 1280,
  height: 1040,
  deviceScaleFactor: 1,
  mobile: false,
});
await send('Page.navigate', { url });
await sleep(2200);

const info = await evaluate(`(() => {
  const css = [];
  for (const sheet of document.styleSheets) {
    for (const rule of sheet.cssRules) {
      if (rule.cssText && rule.cssText.includes('backdrop-filter')) css.push(rule.selectorText || rule.cssText.slice(0, 60));
    }
  }
  return {
    webgl2: !!document.createElement('canvas').getContext('webgl2'),
    glassCanvases: [...document.querySelectorAll('canvas.lg-canvas')].map(c => ({ px: c.width + 'x' + c.height, css: c.clientWidth + 'x' + c.clientHeight })),
    metaballCanvases: document.querySelectorAll('canvas.meta-canvas').length,
    unsupported: document.querySelectorAll('.lg-unsupported').length,
    tabs: [...document.querySelectorAll('[role=tab]')].map(b => b.textContent),
    selected: document.querySelector('[role=tab][aria-selected=true]')?.textContent,
    layers: [...document.querySelectorAll('.lg-surface')].length,
    frostRulesWithBackdrop: css,
  };
})()`);
console.log('PAGE INFO:', JSON.stringify(info, null, 2));

await shot('01-top.png');

// 两张对照卡片特写
const cardClips = await evaluate(`[...document.querySelectorAll('.compare .stage')].map(el => {
  const r = el.getBoundingClientRect();
  return { x: r.x, y: r.y + window.scrollY, width: r.width, height: r.height };
})`);
for (let i = 0; i < cardClips.length; i++) await shot(`01-compare-${i}.png`, cardClips[i]);

// --- Tabs 切换 ---
const tabsRect = await evaluate(`(() => {
  const el = document.querySelector('.stage-tabs');
  const r = el.getBoundingClientRect();
  return { x: r.x, y: r.y, width: r.width, height: r.height, inner: { x: r.x, y: r.y + window.scrollY, width: r.width, height: r.height } };
})()`);
await evaluate(`document.querySelector('.stage-tabs').scrollIntoView({ block: 'center' })`);
await sleep(700);
const tabsClip = await evaluate(`(() => {
  const r = document.querySelector('.stage-tabs').getBoundingClientRect();
  return { x: Math.max(0, r.x - 10), y: Math.max(0, r.y + window.scrollY - 10), width: Math.min(1280, r.width + 20), height: r.height + 20 };
})()`);
await shot('02-tabs-before.png', tabsClip);

await evaluate(`(() => {
  const btn = [...document.querySelectorAll('[role=tab]')].find(b => b.textContent.includes('消息'));
  btn && btn.click();
})()`);
await sleep(180);
await shot('03-tabs-spring.png', tabsClip);
await sleep(900);
await shot('04-tabs-after.png', tabsClip);
const tabState = await evaluate(`(() => ({
  selected: document.querySelector('[role=tab][aria-selected=true]')?.textContent,
  caption: document.querySelector('.stage-tabs .stage-caption')?.textContent,
  lensTransform: document.querySelector('.tabs-lens')?.style.transform,
}))()`);
console.log('TAB STATE:', JSON.stringify(tabState));

// --- Metaball 按钮悬停融合 ---
await evaluate(`document.querySelector('.stage-meta').scrollIntoView({ block: 'center' })`);
await sleep(700);
const metaBox = await evaluate(`(() => {
  const btn = document.querySelector('.meta-btn');
  const r = btn.getBoundingClientRect();
  return { x: r.x, y: r.y, width: r.width, height: r.height, cx: r.x + r.width / 2, cy: r.y + r.height / 2, pageY: r.y + window.scrollY };
})()`);
const metaClip = { x: metaBox.x - 12, y: metaBox.pageY - 12, width: metaBox.width + 24, height: metaBox.height + 24 };
await shot('05-metaball-before.png', metaClip);
await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: metaBox.cx, y: metaBox.cy });
await sleep(800);
await shot('06-metaball-merged.png', metaClip);
const metaHover = await evaluate(`(() => {
  const btn = document.querySelector('.meta-btn');
  const r = btn.getBoundingClientRect();
  return { rect: { x: r.x, y: r.y, w: r.width, h: r.height }, label: btn.getAttribute('aria-label') };
})()`);
console.log('META:', JSON.stringify(metaHover));

// 点击按钮计数
await send('Input.dispatchMouseEvent', { type: 'mousePressed', x: metaBox.cx, y: metaBox.cy, button: 'left', clickCount: 1 });
await send('Input.dispatchMouseEvent', { type: 'mouseReleased', x: metaBox.cx, y: metaBox.cy, button: 'left', clickCount: 1 });
await sleep(400);
const clickCaption = await evaluate(`document.querySelector('.stage-meta .stage-caption')?.textContent`);
console.log('META CLICK:', clickCaption);

console.log('CONSOLE ERRORS:', errors.length ? errors : 'none');
console.log('UNSUPPORTED WEBGL2:', info.unsupported);

ws.close();
cleanup();
