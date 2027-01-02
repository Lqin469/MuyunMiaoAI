import { useMemo, useRef, useState } from 'react';
import { DEFAULT_GLASS_OPTIONS } from '../glass/renderer';
import type { GlassOptions } from '../glass/renderer';
import { SPRING_MERGE } from '../glass/spring';
import { useGlassRenderer } from '../glass/useGlassRenderer';
import { useSpring } from '../hooks/useSpring';

// 与 CSS 中 .meta-* 的布局像素保持一致
const W = 340;
const H = 96;
const ICON = { x: 46, y: 48, r: 21 };
const BTN = { cx: 208, cy: 48, hw: 112, hh: 33 };

// 转换到「相对画布中心」的 p 空间（y 向下），与着色器 uniform 约定一致
const CENTER_X = W / 2;
const CENTER_Y = H / 2;

export interface LiquidMetaballButtonProps {
  label: string;
  onClick?: () => void;
}

/**
 * Metaball 液态按钮：
 * - 图标（水滴圆）和按钮本体（圆角矩形）各自是 SDF，用 smooth-min 融合；
 * - 悬停 / 按下时拉丝胶囊从图标伸入本体，k 从 1 → 26，呈现「水滴拉丝融进本体」；
 * - 图标与文字都是顶层 DOM，锐利不糊；WebGL2 只画玻璃/液体光学层。
 */
export function LiquidMetaballButton({ label, onClick }: LiquidMetaballButtonProps) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const [hover, setHover] = useState(false);
  const [focused, setFocused] = useState(false);
  const [pressed, setPressed] = useState(false);

  const engaged = hover || focused || pressed;
  const spring = useSpring(engaged ? 1 : 0, SPRING_MERGE);
  const merge = Math.min(1, Math.max(0, spring.value));

  const options = useMemo<GlassOptions>(
    () => ({
      ...DEFAULT_GLASS_OPTIONS,
      mode: 'metaball',
      material: 'clear',
      refraction: 24,
      dispersion: 0.1,
      radius: 30,
      bevel: 18,
      lensZoom: 1,
      tint: 0,
      buttonCenter: [BTN.cx - CENTER_X, BTN.cy - CENTER_Y],
      buttonHalf: [BTN.hw, BTN.hh],
      iconCenter: [ICON.x - CENTER_X, ICON.y - CENTER_Y],
      iconRadius: ICON.r,
      merge,
    }),
    [merge],
  );
  useGlassRenderer(canvasRef, options);

  return (
    <button
      type="button"
      className="meta-btn"
      aria-label={label}
      style={{ width: W, height: H }}
      onPointerEnter={() => setHover(true)}
      onPointerLeave={() => {
        setHover(false);
        setPressed(false);
      }}
      onPointerDown={() => setPressed(true)}
      onPointerUp={() => setPressed(false)}
      onPointerCancel={() => setPressed(false)}
      onFocus={() => setFocused(true)}
      onBlur={() => {
        setFocused(false);
        setHover(false);
        setPressed(false);
      }}
      onClick={onClick}
    >
      {/* Layer 2：WebGL2 Metaball 光学层 */}
      <canvas ref={canvasRef} className="meta-canvas" aria-hidden="true" />
      {/* Layer 3：独立 DOM 图标与文字 */}
      <span
        className="meta-icon"
        aria-hidden="true"
        style={{ left: ICON.x, top: ICON.y, width: ICON.r * 2, height: ICON.r * 2 }}
      >
        <svg viewBox="0 0 24 24" width="22" height="22" fill="none">
          <path
            d="M12 2.6c0 0-6.4 7-6.4 12a6.4 6.4 0 0 0 12.8 0c0-5-6.4-12-6.4-12Z"
            fill="rgba(255,255,255,0.96)"
          />
          <ellipse cx="10" cy="14.4" rx="1.8" ry="2.6" fill="rgba(150,215,255,0.55)" />
        </svg>
      </span>
      <span className="meta-label" style={{ left: BTN.cx, top: BTN.cy }}>
        {label}
      </span>
    </button>
  );
}
