import { drawBackground } from './background';
import type { GlassRenderer } from './renderer';

/**
 * 场景调度器：单一 rAF 循环驱动底层背景重绘，并让所有玻璃渲染器按同一时钟出帧。
 * 注意：背景 Canvas 是页面底层 DOM，WebGL2 画布只读取其像素作为纹理。
 */
export class LiquidScene {
  private bg: HTMLCanvasElement | null = null;
  private renderers = new Set<GlassRenderer>();
  private raf = 0;
  private startTs = 0;

  attach(bg: HTMLCanvasElement): void {
    this.bg = bg;
    this.startTs = performance.now();
    cancelAnimationFrame(this.raf);
    this.raf = requestAnimationFrame(this.loop);
  }

  detach(): void {
    cancelAnimationFrame(this.raf);
    this.bg = null;
  }

  add(renderer: GlassRenderer): void {
    this.renderers.add(renderer);
  }

  remove(renderer: GlassRenderer): void {
    this.renderers.delete(renderer);
  }

  private loop = (now: number): void => {
    const bg = this.bg;
    if (bg) {
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const cssW = Math.max(1, bg.clientWidth);
      const cssH = Math.max(1, bg.clientHeight);
      const pw = Math.round(cssW * dpr);
      const ph = Math.round(cssH * dpr);
      if (bg.width !== pw || bg.height !== ph) {
        bg.width = pw;
        bg.height = ph;
      }
      const ctx = bg.getContext('2d', { alpha: false });
      if (ctx) {
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
        drawBackground(ctx, cssW, cssH, now - this.startTs);
      }
      for (const renderer of this.renderers) {
        renderer.render(bg, now - this.startTs);
      }
    }
    this.raf = requestAnimationFrame(this.loop);
  };
}
