import { useEffect, useRef, useState } from 'react';
import type { RefObject } from 'react';
import { GlassRenderer } from './renderer';
import type { GlassOptions } from './renderer';
import { useLiquidScene } from './sceneContext';

/**
 * 把 WebGL2 渲染器挂到场景 + 组件生命周期上。
 * 返回 true 表示当前环境不支持 WebGL2（由调用方渲染降级提示）。
 */
export function useGlassRenderer(
  canvasRef: RefObject<HTMLCanvasElement | null>,
  options: GlassOptions,
): boolean {
  const scene = useLiquidScene();
  const rendererRef = useRef<GlassRenderer | null>(null);
  const optionsRef = useRef(options);
  optionsRef.current = options;
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas || !scene) return;
    let renderer: GlassRenderer;
    try {
      renderer = new GlassRenderer(canvas);
    } catch (err) {
      console.error('[LiquidGlass] renderer creation failed:', err);
      setFailed(true);
      return;
    }
    if (!renderer.ok) {
      setFailed(true);
      renderer.dispose();
      return;
    }
    renderer.setOptions(optionsRef.current);
    rendererRef.current = renderer;
    scene.add(renderer);
    return () => {
      scene.remove(renderer);
      renderer.dispose();
      if (rendererRef.current === renderer) rendererRef.current = null;
    };
  }, [scene, canvasRef]);

  useEffect(() => {
    rendererRef.current?.setOptions(options);
  }, [options]);

  return failed;
}
