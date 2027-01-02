import { useState } from 'react';
import { LiquidGlass } from './components/LiquidGlass';
import { LiquidMetaballButton } from './components/LiquidMetaballButton';
import { LiquidTabs } from './components/LiquidTabs';
import type { LiquidTabItem } from './components/LiquidTabs';
import { LiquidSceneProvider } from './glass/sceneContext';

const TABS: LiquidTabItem[] = [
  { id: 'home', label: '首页' },
  { id: 'discover', label: '发现' },
  { id: 'inbox', label: '消息' },
  { id: 'me', label: '我的' },
];

export default function App() {
  const [tab, setTab] = useState('discover');
  const [clicks, setClicks] = useState(0);
  const activeTab = TABS.find((t) => t.id === tab)?.label ?? '—';

  return (
    <LiquidSceneProvider>
      <div className="page">
        <header className="hero">
          <div className="kicker">REACT 19 · WEBGL2 · GLSL ES 3.00 · 无 BACKDROP-FILTER</div>
          <h1>
            Liquid Glass <span>液态玻璃</span>
          </h1>
          <p>
            圆角矩形 SDF 计算厚玻璃曲率折射：material <b>clear</b>、refraction <b>44</b>
            ，边缘加 RGB 棱镜色散与菲涅尔高光描边，卡片中心保持清透不发灰。
          </p>
          <div className="hero-tags">
            <span>SDF 曲率折射</span>
            <span>RGB 棱镜色散</span>
            <span>菲涅尔高光描边</span>
            <span>三层防字糊</span>
            <span>spring 0.42</span>
            <span>smooth-min Metaball</span>
          </div>
        </header>

        <section className="block" aria-labelledby="compare-title">
          <div className="section-head">
            <h2 id="compare-title">高反差同屏验证</h2>
            <p>
              背景是滚动的高饱和彩条 + 黑白标尺。上半屏放普通 CSS 毛玻璃（backdrop-filter）作对照，
              下半屏放 WebGL2 真液态玻璃——一秒看清「模糊」与「折射」的差距。
            </p>
          </div>

          <div className="compare">
            <div className="compare-label">上半屏 · 普通 CSS 毛玻璃（backdrop-filter，仅作对照）</div>
            <div className="stage">
              <div className="css-frost-card">
                <span className="pill-badge">对照组 · CSS backdrop-filter: blur(18px) saturate(150%)</span>
                <h3>普通 CSS 毛玻璃</h3>
                <p>
                  背景被模糊成一片灰雾：彩条糊成色块，标尺刻度不可读，边缘没有任何折射、色散或高光描边。
                </p>
              </div>
            </div>

            <div className="compare-label">下半屏 · WebGL2 真液态玻璃（SDF 曲率折射 · refraction 44）</div>
            <div className="stage">
              <LiquidGlass className="demo-card" radius={28} refraction={44} dispersion={0.16} bevel={56}>
                <span className="pill-badge">实验组 · WebGL2 SDF 折射 · material: clear</span>
                <h3>WebGL2 真液态玻璃</h3>
                <p>
                  中心完全清透（彩条与刻度 1:1 清晰），靠近圆角边缘按曲率向内弯折，带 RGB
                  色散彩边与菲涅尔高光；文字在独立 DOM 层，始终锐利。
                </p>
              </LiquidGlass>
            </div>
          </div>
        </section>

        <section className="block" aria-labelledby="tabs-title">
          <div className="section-head">
            <h2 id="tabs-title">液态 Tabs · 凸透镜放大镜</h2>
            <p>
              选中块是一个独立的折射透镜（uZoom 1.38），切换时以 spring 0.42
              弹性回弹；标签文字绘制在顶层 DOM，不进入折射画布。
            </p>
          </div>
          <div className="stage stage-tabs">
            <LiquidTabs items={TABS} value={tab} onChange={setTab} />
            <div className="stage-caption">当前选中：{activeTab}</div>
          </div>
        </section>

        <section className="block" aria-labelledby="meta-title">
          <div className="section-head">
            <h2 id="meta-title">Metaball 按钮 · 水滴拉丝融合</h2>
            <p>
              按钮旁图标与按钮本体是两个 SDF，通过 smooth-min 与水胶囊拉丝融合；悬停、聚焦或按下时，
              图标水滴被「吸」进按钮本体。
            </p>
          </div>
          <div className="stage stage-meta">
            <LiquidMetaballButton label="交给 AI 执行" onClick={() => setClicks((c) => c + 1)} />
            <div className="stage-caption">悬停 / 按下查看液滴融合 · 已触发 {clicks} 次</div>
          </div>
        </section>

        <section className="block" aria-labelledby="arch-title">
          <div className="section-head">
            <h2 id="arch-title">三层防字糊架构与参数</h2>
          </div>
          <ol className="layers">
            <li>
              <b>底层</b>：背景 DOM（固定 2D Canvas 绘制滚动彩条与黑白标尺）
            </li>
            <li>
              <b>中层</b>：WebGL2 折射 Canvas（SDF 法线 → 折射 / 色散 / 菲涅尔，不画任何文字）
            </li>
            <li>
              <b>顶层</b>：独立 DOM 文字层（锐利排版，不经过任何滤镜或纹理采样）
            </li>
          </ol>
          <div className="specs">
            <div>
              <span>material</span>
              <b>clear</b>
            </div>
            <div>
              <span>refraction</span>
              <b>44</b>
            </div>
            <div>
              <span>dispersion</span>
              <b>0.12</b>
            </div>
            <div>
              <span>fresnel</span>
              <b>rim + spec</b>
            </div>
            <div>
              <span>tabs spring</span>
              <b>0.42</b>
            </div>
            <div>
              <span>metaball</span>
              <b>smooth-min</b>
            </div>
          </div>
        </section>

        <footer className="foot">
          沐云杪AI · Liquid Glass WebGL2 组件验证页 · 折射效果完全由 WebGL2 着色器实现，不使用 CSS
          backdrop-filter
        </footer>
      </div>
    </LiquidSceneProvider>
  );
}
