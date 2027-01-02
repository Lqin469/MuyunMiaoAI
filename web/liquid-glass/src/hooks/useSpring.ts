import { useEffect, useRef, useState } from 'react';
import { springSettled, stepSpring } from '../glass/spring';
import type { SpringConfig, SpringState } from '../glass/spring';

/**
 * 轻量 React 弹簧 Hook：目标变化时从当前位移 + 当前速度继续积分（保留动量），
 * 欠阻尼时自然回弹过冲。所有动画在 rAF 中推进，不依赖 CSS transition。
 */
export function useSpring(
  target: number,
  config: SpringConfig,
): { value: number; velocity: number } {
  const [state, setState] = useState<SpringState>({ x: target, v: 0 });
  const stateRef = useRef<SpringState>({ x: target, v: 0 });
  const targetRef = useRef(target);
  targetRef.current = target;
  const rafRef = useRef(0);

  useEffect(() => {
    let last = performance.now();
    cancelAnimationFrame(rafRef.current);

    const tick = (now: number): void => {
      const dt = (now - last) / 1000;
      last = now;
      const goal = targetRef.current;
      const next = stepSpring(stateRef.current, goal, dt, config);
      if (springSettled(next, goal)) {
        stateRef.current = { x: goal, v: 0 };
        setState(stateRef.current);
        return;
      }
      stateRef.current = next;
      setState(next);
      rafRef.current = requestAnimationFrame(tick);
    };

    rafRef.current = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(rafRef.current);
  }, [target, config.stiffness, config.dampingRatio, config.mass]);

  return { value: state.x, velocity: state.v };
}
