/**
 * 底层背景场景（第 1 层）：高饱和滚动彩条 + 黑白标尺 + 大字。
 * 画在固定的 2D Canvas 上，同时作为纹理喂给每个 WebGL2 玻璃画布，
 * 保证「画布采样到的背景」与「肉眼看到的背景」逐像素一致。
 */
const BAR_COLORS = [
  '#ff3b30',
  '#ff9500',
  '#ffd60a',
  '#30d158',
  '#00d4c8',
  '#0a84ff',
  '#5e5ce6',
  '#bf5af2',
  '#ff2d92',
  '#f5f5f7',
];

function mod(n: number, m: number): number {
  return ((n % m) + m) % m;
}

function drawRuler(
  ctx: CanvasRenderingContext2D,
  w: number,
  y: number,
  height: number,
  scroll: number,
  bg: string,
  fg: string,
  ticksFromBottom: boolean,
) {
  ctx.fillStyle = bg;
  ctx.fillRect(0, y, w, height);
  ctx.fillStyle = fg;
  const gap = 10;
  const offset = mod(scroll, gap);
  const first = Math.floor(-offset / gap) - 1;
  ctx.font = '600 11px ui-monospace, SFMono-Regular, Menlo, Consolas, monospace';
  ctx.textBaseline = 'top';
  ctx.textAlign = 'left';
  for (let i = first; i * gap < w + gap; i++) {
    const x = i * gap + offset;
    const worldIndex = Math.round((scroll + x) / gap);
    const major = mod(worldIndex, 5) === 0;
    const big = mod(worldIndex, 10) === 0;
    const len = big ? 22 : major ? 14 : 8;
    ctx.fillRect(x, ticksFromBottom ? y + height - len : y, 1.5, len);
    if (big) {
      const label = String(mod(worldIndex, 100)).padStart(2, '0');
      ctx.fillText(label, x + 4, ticksFromBottom ? y + 7 : y + 13);
    }
  }
}

function drawMarquee(
  ctx: CanvasRenderingContext2D,
  text: string,
  w: number,
  baselineY: number,
  scroll: number,
  fill: string,
  stroke: string,
  size: number,
) {
  ctx.save();
  ctx.font = `800 ${size}px "SF Pro Display", "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif`;
  ctx.textBaseline = 'alphabetic';
  ctx.lineJoin = 'round';
  const period = ctx.measureText(text).width + 90;
  const start = mod(scroll, period);
  ctx.lineWidth = 6;
  ctx.strokeStyle = stroke;
  ctx.fillStyle = fill;
  for (let x = -start; x < w + 20; x += period) {
    ctx.strokeText(text, x, baselineY);
    ctx.fillText(text, x, baselineY);
  }
  ctx.restore();
}

export function drawBackground(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  tMs: number,
): void {
  const t = tMs / 1000;

  // 1. 底色
  ctx.fillStyle = '#06070b';
  ctx.fillRect(0, 0, w, h);

  // 2. 中段高饱和彩条带（向右滚动）—— 覆盖到下半屏对照卡片区域
  const bandTop = h * 0.32;
  const bandH = h * 0.56;
  ctx.save();
  ctx.beginPath();
  ctx.rect(0, bandTop, w, bandH);
  ctx.clip();

  const bw = Math.max(72, w / 10);
  const n = BAR_COLORS.length;
  const shift = mod(t * 54, bw * n);
  const first = Math.floor(-shift / bw) - 1;
  const last = Math.ceil((w - shift) / bw) + 1;
  for (let i = first; i <= last; i++) {
    const x = i * bw + shift;
    ctx.fillStyle = BAR_COLORS[mod(i, n)];
    ctx.fillRect(x + 2, bandTop, bw - 4, bandH);
  }
  // 彩条上再叠黑白细横纹，给折射提供高频细节
  for (let y = bandTop, k = 0; y < bandTop + bandH; y += 26, k++) {
    ctx.fillStyle = k % 2 === 0 ? 'rgba(0,0,0,0.40)' : 'rgba(255,255,255,0.42)';
    ctx.fillRect(0, y, w, 4);
  }
  ctx.restore();

  // 色带上下黑白边条
  ctx.fillStyle = '#050506';
  ctx.fillRect(0, bandTop - 18, w, 18);
  ctx.fillStyle = '#ffffff';
  ctx.fillRect(0, bandTop - 9, w, 9);
  ctx.fillStyle = '#050506';
  ctx.fillRect(0, bandTop + bandH, w, 18);
  ctx.fillStyle = '#ffffff';
  ctx.fillRect(0, bandTop + bandH + 18, w, 7);

  // 3. 顶部白底黑刻度标尺（向左滚动），底部黑底白刻度标尺（向右滚动）
  const rulerH = 44;
  drawRuler(ctx, w, 0, rulerH, t * 82, '#f7f7f9', '#09090b', true);
  drawRuler(ctx, w, h - rulerH, rulerH, -t * 66, '#08080a', '#f7f7f9', false);

  // 4. 色带上下滚动大字
  drawMarquee(
    ctx,
    'LIQUID GLASS · WEBGL2 · SDF REFRACTION 44 · RGB DISPERSION · FRESNEL',
    w,
    bandTop - 44,
    t * 128,
    '#ffffff',
    'rgba(0,0,0,0.9)',
    34,
  );
  drawMarquee(
    ctx,
    'MIAO · CLEAR MATERIAL · THREE-LAYER SHARP TEXT · SMOOTH-MIN METABALL',
    w,
    bandTop + bandH + 68,
    -t * 104,
    '#ffe95a',
    'rgba(0,0,0,0.92)',
    32,
  );
}
