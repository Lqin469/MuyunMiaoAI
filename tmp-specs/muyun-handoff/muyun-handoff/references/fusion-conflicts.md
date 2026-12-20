# 融合冲突与"一模一样"的复刻方法

融合项目 90% 的时间花在两件事上：**让他们不打架**，**让他们看起来是同一个产品**。

---

## 一、动效复刻

### 原则：抄数值，不抄感觉

"看起来差不多"是本协议明确禁止的验收方式。动效的差异 90% 来自四个数值：**duration（时长）、easing（缓动）、delay（延迟）、trigger（触发条件）**。把这四个抄准，观感就一致；凭感觉调，永远差一点。

### 从哪里抄

| 源项目用的方案 | 去哪里找 | 抄什么 |
|---|---|---|
| CSS transition/animation | `.css` / `.scss` 里的 `transition:`、`@keyframes` | duration、timing-function、delay、iteration、关键帧百分比 |
| Tailwind | `tailwind.config.*` 的 `transitionDuration` / `transitionTimingFunction` / `keyframes` | 自定义的时长与曲线 |
| Framer Motion | `<motion.div transition={{...}}>`、`variants` | `duration`、`ease`（数组形式就是 cubic-bezier）、`delay`、`staggerChildren` |
| GSAP | `gsap.to(el, {...})`、`timeline()` | `duration`、`ease`（字符串，如 `power2.out`）、`stagger` |
| anime.js | `anime({...})` | `duration`、`easing`、`delay`、`direction` |
| Web Animations API | `el.animate(keyframes, options)` | `duration`、`easing`、`iterations` |
| Lottie | `.json` 里的 `ip`/`op`/`fr` | 帧率与时长（`(op-ip)/fr` 秒） |
| 移动端原生 | `animateWithDuration:`、`ValueAnimator`、`Animated.timing` | duration、曲线类型（spring 的 stiffness/damping） |

### 常用缓动的换算（跨方案移植必备）

| 名称 | CSS | Framer Motion | GSAP |
|---|---|---|---|
| 标准 | `cubic-bezier(0.4, 0, 0.2, 1)` | `[0.4, 0, 0.2, 1]` | `power2.inOut` |
| 减速（进入） | `cubic-bezier(0, 0, 0.2, 1)` | `[0, 0, 0.2, 1]` | `power2.out` |
| 加速（退出） | `cubic-bezier(0.4, 0, 1, 1)` | `[0.4, 0, 1, 1]` | `power2.in` |
| 弹性 | — | `{type:'spring', stiffness:300, damping:30}` | `elastic.out(1, 0.5)` |

Material 的常见时长：小元素进出 150–200ms，中等面板 250–300ms，全屏转场 300–400ms。源项目若不是这个量级，说明它有明确的设计意图，**照抄，不要"顺手规范成 300ms"**。

### 复刻的正确姿势（按保真度排序）

1. **整段搬**：组件 + 样式 + 动效配置原样搬入，只改数据来源。保真度最高。
2. **搬结构换实现**：结构照搬，动效库换成本项目的（如 GSAP → CSS），**逐帧对照录屏**校准。
3. **重写**：只在许可证不允许或许可证要求重写时用，保真度最难保证，必须录屏比对。

**不要**"我理解它的意图，用更优雅的方式实现"。用户要的是"一模一样"，优雅是第二位的。

### 动效验收方法

```bash
# 1. 源项目录屏（固定视口、固定操作序列）
# 2. 新项目同样操作录屏
# 3. 逐帧导出对比
ffmpeg -i src.mp4 -vf fps=60 frames/src_%04d.png
ffmpeg -i new.mp4 -vf fps=60 frames/new_%04d.png
```

肉眼对齐三个点：**起始帧位置、中间帧运动轨迹、结束帧停顿**。三者一致即视为复刻成功。

---

## 二、视觉复刻

### 先抽 token，再改页面

不要"一页一页调样式"，先建立统一 token 层，再让所有页面消费它。

从源项目提取（按优先级）：

1. **颜色**：CSS 变量、tailwind `colors`、主题文件 → 归并成一套语义色（`bg/surface/text/primary/border/danger`）
2. **字号与行高**：`font-size` 组合 → 收敛成 6–8 级
3. **间距**：出现的所有 padding/margin/gap → 收敛到 4 的倍数阶梯
4. **圆角 / 阴影 / 描边**：各收敛 3–4 档
5. **字体**：family + weight + fallback（fallback 决定中文渲染差异）
6. **栅格与断点**：容器宽度、断点值

产物：`src/theme/tokens.css`（或 `theme.ts`）。**全项目只允许引用 token，禁止散落硬编码色值**。

### 截图比对流程

1. 固定视口（如 1440×900）、固定 DPR（2）、固定字体加载完成状态
2. 两边截同一页面（Playwright `page.screenshot({fullPage:true})`）
3. 并排看 + 差分看（`pixelmatch` 或任何图片 diff 工具）
4. 差异分类处理：

| 差异 | 常见原因 | 处理 |
|---|---|---|
| 整页偏移几像素 | 默认 margin / box-sizing 不同 | 统一 reset |
| 字重/字宽不同 | 字体未加载或 fallback 不同 | 同字体、同 weight、`font-display: swap` 会导致截图偏 |
| 图标大小不一致 | 图标库 viewBox 不同 | 统一尺寸容器，图标按 `1em` 缩放 |
| 圆角/阴影"差一点" | 数值没抄全（如 `0 2px 8px rgba(0,0,0,.08)` 少抄了透明度） | 从源码原样抄 |
| 间距节奏不同 | 用的不是同一套 spacing 阶梯 | 强制走 token |

---

## 三、技术冲突清单（按踩坑频率排序）

### 1. 双份 React / 双份 Vue（最致命）

**症状**：`Invalid hook call`、`useContext` 返回 null、组件渲染空白但无报错。

**原因**：vendor 里的组件依赖了另一份 React 实例。

**处理**：
- npm/pnpm：`resolutions` / `pnpm.overrides` 强制单版本；pnpm 还需 `dedupe-peer-dependents`
- 库代码用 `peerDependencies` 而非 `dependencies`
- 构建层加 alias 指向同一份：`resolve.alias: { react: path.resolve('./node_modules/react') }`
- 验证：`npm ls react` 只能出现一个版本

### 2. 双份 CSS-in-JS 运行时

**症状**：样式时有时无、生产环境丢样式、className 哈希冲突。

**原因**：styled-components / emotion 被打包了两份，各管各的样式表。

**处理**：同上，强制单实例；或统一成一个方案，另一个项目的样式在移植时转成 CSS Module。

### 3. 全局样式互相污染

**症状**：引入 B 的组件后，A 的按钮变了样。

**原因**：B 带了全局 reset 或宽泛选择器（`button {}`、`* {}`）。

**处理**：
- 容器作用域：`<div class="vendor-b">`，B 的样式限定在 `.vendor-b` 内（PostCSS `postcss-prefix-selector` 可自动加前缀）
- 禁用 `!important` 战争，改用 CSS 层叠层 `@layer`（现代浏览器支持）
- 只保留一套 reset

### 4. z-index 军备竞赛

**症状**：弹窗被遮、下拉框钻到页面底下。

**处理**：定义全局层级表（`--z-modal: 1000; --z-dropdown: 900; --z-toast: 1100`），禁止裸写 `z-index: 9999`。移植时把 vendor 里的魔法数字映射到层级表。

### 5. 路由冲突

**症状**：两个项目都用 `/settings`，跳转到了错的地方。

**处理**：按功能域划分前缀（`/crm/*`、`/analytics/*`），或整体挂到子路径 `/app/repoA/*`。禁止在同一个前缀下混装两个来源的路由。

### 6. 状态管理分裂

**症状**：A 的组件改了数据，B 的组件不更新。

**处理**：**不要试图让两套 store 互相订阅**。在 adapter 层做单向同步：以自有 store 为准，vendor 组件的状态通过 props/回调驱动；确实需要全局共享的，只保留一个真源。

### 7. 依赖版本打架

| 冲突 | 处理 |
|---|---|
| 同一个库两个大版本 | 优先统一；不能统一时用别名依赖（`lodash3@npm:lodash@3`），并在 `PROVENANCE.md` 记原因 |
| dayjs / moment / date-fns 并存 | 统一成一个，移植时改调用（工作量常被低估） |
| 两套图标库 | 统一成一个，缺失图标单独补 SVG |
| 两套请求库（axios + fetch 封装） | 统一拦截器层，vendor 的请求走 adapter |

### 8. 构建与产物

| 问题 | 处理 |
|---|---|
| 两个项目用了不同构建工具 | 以宿主为准，把另一个的源码当普通源码处理（丢掉它的构建配置） |
| 环境变量前缀不同（`VITE_` / `REACT_APP_`） | 在构建层做映射，别改 vendor 源码 |
| 路径别名不同（`@/` 指向不同目录） | 统一别名表，冲突的改为 `@repoA/` |
| SSR/水合不一致 | vendor 组件若用了 `window`，加客户端 guard 或 `dynamic(..., {ssr:false})` |
| 包体暴涨 | 移植后跑 bundle 分析，超过预算的按需加载或换实现 |

### 9. 其他高频

- **字体**：两边字体不同 → 中文行高差异明显，统一字体栈
- **i18n**：key 冲突 → 加 `vendor.<source>.` 前缀；不要在一个 namespace 里混
- **全局事件**：vendor 里 `window.addEventListener` 未清理 → 内存泄漏、行为叠加
- **定时器**：`setInterval` 未清理 → 切页面后仍在跑
- **无障碍**：移植时容易丢 `aria-*` 与键盘操作，验收时要补

---

## 四、性能预算（移植前先定，否则后期无法收敛）

| 指标 | 建议上限 | 超出后的处理 |
|---|---|---|
| 首屏 JS（gzip） | 200 KB | 拆包、按需加载、换轻量实现 |
| 首屏 LCP | 2.5s | 图片优化、字体预加载、减少阻塞脚本 |
| 动效帧率 | 稳定 60fps | 用 transform/opacity，避免触发布局 |
| 依赖数量 | 新增 ≤5 个 | 超过就重新评估"搬源码"是否划算 |

在 F2 决策时就把"代价"里的包体数字写出来，让用户在**功能 vs 体积**之间做选择，而不是等做完才发现。

---

## 五、融合验收清单

- [ ] 每个 vendor 文件都有来源头（repo / commit / license / 原路径 / 改动）
- [ ] `npm ls <核心库>` 无重复版本
- [ ] 全项目只有一套设计 token，无散落硬编码色值
- [ ] 全局样式无外溢（抽一个页面单独渲染，视觉不异常）
- [ ] 每个移植功能按源项目路径走通一遍
- [ ] 动效数值有出处（记录在 `FUSION/DECISIONS.md`）
- [ ] 截图并排比对通过
- [ ] 包体在预算内
- [ ] `THIRD-PARTY.md` 与实际 vendor 目录一一对应
