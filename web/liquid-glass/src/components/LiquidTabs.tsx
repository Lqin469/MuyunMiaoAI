import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import { SPRING_TAB } from '../glass/spring';
import { useSpring } from '../hooks/useSpring';
import { LiquidGlass } from './LiquidGlass';

export interface LiquidTabItem {
  id: string;
  label: string;
  icon?: ReactNode;
}

export interface LiquidTabsProps {
  items: LiquidTabItem[];
  /** 受控值；不传则内部管理 */
  value?: string;
  defaultValue?: string;
  onChange?: (id: string) => void;
}

/**
 * 液态 Tabs：选中块是一个独立的凸透镜（lensZoom 1.38），
 * 位置用 spring(0.42) 回弹；标签文字是顶层 DOM，不进入折射画布。
 */
export function LiquidTabs({ items, value, defaultValue, onChange }: LiquidTabsProps) {
  const [internal, setInternal] = useState(defaultValue ?? items[0]?.id ?? '');
  const activeId = value ?? internal;

  const trackRef = useRef<HTMLDivElement>(null);
  const btnRefs = useRef<Record<string, HTMLButtonElement | null>>({});
  const [lens, setLens] = useState({ x: 0, w: 0 });

  const select = (id: string): void => {
    if (value === undefined) setInternal(id);
    onChange?.(id);
  };

  const measure = useCallback((): void => {
    const el = btnRefs.current[activeId];
    const track = trackRef.current;
    if (!el || !track) return;
    const er = el.getBoundingClientRect();
    const tr = track.getBoundingClientRect();
    const nextX = er.left - tr.left;
    const nextW = er.width;
    setLens((prev) =>
      Math.abs(prev.x - nextX) < 0.25 && Math.abs(prev.w - nextW) < 0.25
        ? prev
        : { x: nextX, w: nextW },
    );
  }, [activeId]);

  useLayoutEffect(() => {
    measure();
  }, [measure, items]);

  useEffect(() => {
    window.addEventListener('resize', measure);
    const ro = new ResizeObserver(measure);
    if (trackRef.current) ro.observe(trackRef.current);
    for (const btn of Object.values(btnRefs.current)) {
      if (btn) ro.observe(btn);
    }
    return () => {
      window.removeEventListener('resize', measure);
      ro.disconnect();
    };
  }, [measure, items]);

  // spring 0.42：stiffness 420 / dampingRatio 0.42，欠阻尼回弹
  const spring = useSpring(lens.x, SPRING_TAB);
  // 运动中按速度给透镜一点点形变（弹性手感），静止后回到 1
  const bounceScale = 1 + Math.min(0.06, Math.abs(spring.velocity) / 4000);

  return (
    <div className="tabs" ref={trackRef} role="tablist" aria-label="液态玻璃标签页">
      <div
        className="tabs-lens"
        aria-hidden="true"
        style={{
          width: lens.w,
          opacity: lens.w > 0 ? 1 : 0,
          transform: `translate3d(${spring.value}px, 0, 0) scale(${bounceScale})`,
        }}
      >
        <LiquidGlass
          className="tabs-lens-glass"
          radius={999}
          refraction={44}
          dispersion={0.15}
          bevel={22}
          lensZoom={1.38}
        />
      </div>
      {items.map((item) => (
        <button
          key={item.id}
          ref={(el) => {
            btnRefs.current[item.id] = el;
          }}
          type="button"
          role="tab"
          aria-selected={item.id === activeId}
          className="tab-btn"
          onClick={() => select(item.id)}
        >
          {item.icon}
          <span>{item.label}</span>
        </button>
      ))}
    </div>
  );
}
