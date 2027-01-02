import { createContext, useContext, useEffect, useMemo, useRef } from 'react';
import type { ReactNode } from 'react';
import { LiquidScene } from './scene';

const SceneContext = createContext<LiquidScene | null>(null);

export function useLiquidScene(): LiquidScene | null {
  return useContext(SceneContext);
}

/**
 * 底层背景宿主：
 * DOM 顺序 = 底层《canvas.scene-bg》 → 页面内容 → 各玻璃组件的《canvas.lg-canvas》 → DOM 文字层。
 */
export function LiquidSceneProvider({ children }: { children: ReactNode }) {
  const bgRef = useRef<HTMLCanvasElement>(null);
  const scene = useMemo(() => new LiquidScene(), []);

  useEffect(() => {
    const bg = bgRef.current;
    if (!bg) return;
    scene.attach(bg);
    return () => scene.detach();
  }, [scene]);

  return (
    <SceneContext.Provider value={scene}>
      <canvas ref={bgRef} className="scene-bg" aria-hidden="true" />
      {children}
    </SceneContext.Provider>
  );
}
