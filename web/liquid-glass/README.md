# Liquid Glass · React + WebGL2 组件与验证页

用 **React 19 + WebGL2（GLSL ES 3.00）** 实现苹果 iOS 26 风格 Liquid Glass 液态玻璃组件，并附高反差同屏验证页。
液态玻璃组件本身**不使用任何 CSS `backdrop-filter`**（`backdrop-filter` 只出现在上半屏对照组）。

## 运行

```bash
cd web/liquid-glass
npm install
npm run dev        # http://127.0.0.1:5178
npm run build      # tsc + vite build + 生成 dist-single/index.html 单文件
npm test           # 弹簧物理单测 + 静态规范检查
```

构建后的 `dist-single/index.html` 是**单文件**（JS/CSS 全部内联），可直接双击用浏览器打开，无需服务器。
需要浏览器支持 WebGL2（Chrome / Edge / Safari 15+ / Firefox）。

## 四条硬规范如何落地

| 规范 | 实现 |
|---|---|
| 1. 光学材质与真实折射 | `src/glass/glsl.ts` 用 `sdRoundBox` 计算圆角矩形 SDF，按边缘厚度 `t = -d / bevel` 求曲率 `bend = pow(1 - t, 1.65)` 与法线方向，沿法线反向采样背景纹理；`material: clear`、`refraction: 44`（`DEFAULT_GLASS_OPTIONS`）；验证页卡片用 `bevel: 56` 让边缘弯折带清晰可见，R/G/B 三通道采样偏移不同（验证页 `dispersion: 0.16`，默认 0.12）产生棱镜色散；`rim / spec / sheen / hair` 合成菲涅尔高光描边；中心 `bend → 0` 直接显示原始背景，不叠灰 |
| 2. 苹果级物理动态交互 | `LiquidTabs` 选中块是独立透镜（`uZoom 1.38` + 桶形畸变），位置由 `useSpring`（`SPRING_TAB = { stiffness: 420, dampingRatio: 0.42 }`，即 spring 0.42）驱动欠阻尼回弹；`LiquidMetaballButton` 在片元着色器里用 `smin()` + 拉丝胶囊 `sdCapsule` 把图标水滴与按钮本体融合（`uMerge` 由弹簧驱动） |
| 3. 三层防字糊架构 | 底层：`LiquidSceneProvider` 的固定 2D Canvas（滚动彩条 + 黑白标尺）；中层：`LiquidGlass` 里的 `<canvas class="lg-canvas">`（纯光学层，不画任何字）；顶层：`<div class="lg-content">` 独立 DOM 文字/图标层。WebGL2 画布只上传背景 2D Canvas 为纹理，从不接触 DOM 文字 |
| 4. 高反差同屏验证页 | `src/App.tsx`：上半屏 `.css-frost-card`（`backdrop-filter: blur(18px) saturate(150%)` 对照），下半屏 `<LiquidGlass>`（WebGL2 SDF 折射 44）；背景为 `src/glass/background.ts` 绘制的高饱和滚动彩条 + 黑白标尺 |

## 目录

```
src/
  glass/
    glsl.ts             GLSL ES 3.00 顶点/片元着色器（SDF、折射、色散、菲涅尔、smin）
    renderer.ts         WebGL2 渲染器（纹理上传、uniform、上下文丢失恢复）
    scene.ts            单 rAF 调度：底层 2D 背景 + 所有玻璃画布
    sceneContext.tsx    底层背景 Canvas 宿主（React Context）
    background.ts       高反差滚动彩条 / 黑目标尺 / 滚动大字（2D Canvas）
    spring.ts           弹簧积分纯函数（SPRING_TAB = spring 0.42）
    useGlassRenderer.ts 组件生命周期挂载渲染器 + WebGL2 不支持降级
  hooks/useSpring.ts    rAF 弹簧 Hook
  components/
    LiquidGlass.tsx     三层结构玻璃容器（plate / lens）
    LiquidTabs.tsx      液态 Tabs（凸透镜选中块 + 弹簧回弹）
    LiquidMetaballButton.tsx  按钮 + 图标水滴 smooth-min 融合
  App.tsx               高反差同屏验证页
  styles.css            样式（.css-frost-card 为唯一允许 backdrop-filter 的对照组）
tests/spring.test.ts    弹簧物理单测（node --experimental-strip-types）
scripts/check-static.mjs 静态规范检查
scripts/inline.mjs      构建单文件验证页
scripts/browser-verify.mjs 可选：无头 Chrome 截图与交互验证（需本机 Chrome）
```

## 验证

- `npm test`：弹簧物理 4 条单测 + 静态规范检查（SDF/色散/菲涅尔/三层结构/spring 0.42/液态组件无 backdrop-filter）。
- `npm run build`：TypeScript 严格检查 + Vite 构建 + 生成单文件 `dist-single/index.html`。
- `node scripts/browser-verify.mjs`：无头 Chrome + CDP 实测（WebGL2 可用、0 个不支持提示、控制台 0 报错；Tab 切换后选中态与透镜位移正确；按钮悬停出现液滴拉丝融合；截图输出到 `.verify/`）。

## 复用为组件

```tsx
import { LiquidSceneProvider } from './glass/sceneContext';
import { LiquidGlass } from './components/LiquidGlass';

<LiquidSceneProvider>
  <LiquidGlass radius={28} refraction={44} dispersion={0.12} bevel={28}>
    <h3>标题（DOM 层，锐利）</h3>
    <p>内容</p>
  </LiquidGlass>
</LiquidSceneProvider>
```

- `LiquidGlass` 必须放在 `LiquidSceneProvider` 内（依赖全局底层背景纹理才能真实折射背景）。
- 背景需保持在固定底层；玻璃组件只折射「底层背景 Canvas」，不会折射其上方其他 DOM 内容（这是三层防字糊架构的必然结果）。
- 若用 WebView 嵌入 Android，请确保 WebView 启用 WebGL2（Android System WebView / Chrome 均默认支持），并保留 `LiquidSceneProvider` 作为底层。

## 已知边界

- 仅支持 WebGL2；不支持时组件显示红色降级提示。
- 每块玻璃每帧上传一次背景纹理，页面玻璃数量建议控制在 10 块以内。
- 高抗锯齿用 alpha 平滑 1px 过渡；极低端 GPU 可把 `devicePixelRatio` 上限从 2 调到 1.5。
