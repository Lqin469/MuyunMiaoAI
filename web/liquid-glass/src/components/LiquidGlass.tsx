import { useMemo, useRef } from 'react';
import type { CSSProperties, ReactNode } from 'react';
import { DEFAULT_GLASS_OPTIONS } from '../glass/renderer';
import type { GlassOptions } from '../glass/renderer';
import { useGlassRenderer } from '../glass/useGlassRenderer';

export interface LiquidGlassProps {
  /** 圆角半径（CSS px） */
  radius?: number;
  /** 折射强度（CSS px），clear 默认 44 */
  refraction?: number;
  /** RGB 棱镜色散系数，默认 0.12 */
  dispersion?: number;
  /** 厚玻璃边缘折射区宽度（CSS px） */
  bevel?: number;
  /** 凸透镜倍率：>1 时作为放大镜（Tabs 选中块） */
  lensZoom?: number;
  /** 0 = clear */
  tint?: number;
  className?: string;
  contentClassName?: string;
  style?: CSSProperties;
  children?: ReactNode;
}

/**
 * Liquid Glass 液态玻璃容器 —— 强制三层防字糊架构：
 *   底层：页面固定背景 DOM（2D Canvas 彩条 / 标尺）
 *   中层：本组件的《canvas.lg-canvas》（WebGL2 折射，严禁画字）
 *   顶层：《div.lg-content》独立 DOM 文字层（始终锐利）
 * 不使用任何 CSS 背景滤镜（折射全部由 WebGL2 着色器完成）。
 */
export function LiquidGlass({
  radius = 28,
  refraction = 44,
  dispersion = 0.12,
  bevel = 26,
  lensZoom = 1,
  tint = 0,
  className = '',
  contentClassName = '',
  style,
  children,
}: LiquidGlassProps) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const options = useMemo<GlassOptions>(
    () => ({
      ...DEFAULT_GLASS_OPTIONS,
      mode: 'plate',
      material: 'clear',
      refraction,
      dispersion,
      radius,
      bevel,
      lensZoom,
      tint,
    }),
    [radius, refraction, dispersion, bevel, lensZoom, tint],
  );
  const unsupported = useGlassRenderer(canvasRef, options);

  return (
    <div className={`lg-surface ${className}`} style={{ borderRadius: radius, ...style }}>
      {/* Layer 2：WebGL2 折射画布 —— 只画光学玻璃，不画任何文字 */}
      <canvas ref={canvasRef} className="lg-canvas" aria-hidden="true" />
      {/* Layer 3：独立 DOM 文字/内容层 —— 不经过纹理采样，保证锐利 */}
      <div className={`lg-content ${contentClassName}`}>{children}</div>
      {unsupported && (
        <div className="lg-unsupported" role="alert">
          当前环境不支持 WebGL2，无法渲染液态折射层
        </div>
      )}
    </div>
  );
}
