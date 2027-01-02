/**
 * 物理弹簧积分（纯函数，可单测）。
 * 采用半隐式欧拉 + 固定子步长，避免大 dt 时数值发散。
 * dampingRatio = 0.42 表示欠阻尼（会回弹过冲），对应「spring 0.42」。
 */
export interface SpringConfig {
  stiffness: number;
  dampingRatio: number;
  mass: number;
}

export interface SpringState {
  x: number;
  v: number;
}

/** Tabs 选中块专用：stiffness 420 / dampingRatio 0.42 / mass 1 */
export const SPRING_TAB: SpringConfig = { stiffness: 420, dampingRatio: 0.42, mass: 1 };
/** 按钮液滴融合：稍软，避免抖动 */
export const SPRING_MERGE: SpringConfig = { stiffness: 300, dampingRatio: 0.62, mass: 1 };

export function stepSpring(
  state: SpringState,
  target: number,
  dtSec: number,
  cfg: SpringConfig,
): SpringState {
  const dt = Math.max(0, Math.min(dtSec, 0.05));
  if (dt === 0) return state;
  const sub = Math.max(1, Math.ceil(dt / (1 / 240)));
  const h = dt / sub;
  const damping = 2 * cfg.dampingRatio * Math.sqrt(cfg.stiffness * cfg.mass);
  let { x, v } = state;
  for (let i = 0; i < sub; i++) {
    const a = (-cfg.stiffness * (x - target) - damping * v) / cfg.mass;
    v += a * h;
    x += v * h;
  }
  return { x, v };
}

export function springSettled(state: SpringState, target: number, eps = 0.001): boolean {
  return Math.abs(state.x - target) < eps && Math.abs(state.v) < eps * 25;
}

export function clamp(value: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, value));
}
