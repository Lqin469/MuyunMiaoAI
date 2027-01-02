/**
 * 静态规范检查（npm test 的一部分）：
 * 守住用户提出的 4 条硬规范，防止后续改动走样。
 */
import { readFileSync, existsSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const read = (rel) => readFileSync(join(root, rel), 'utf8');
const failures = [];
const check = (cond, msg) => {
  if (!cond) failures.push(msg);
};

const glsl = read('src/glass/glsl.ts');
check(glsl.includes('sdRoundBox'), 'GLSL 必须使用圆角矩形 SDF (sdRoundBox)');
check(glsl.includes('smin('), 'GLSL 必须使用 SDF smooth-min 实现 Metaball');
check(glsl.includes('sdCapsule'), 'GLSL 必须包含拉丝胶囊 SDF (sdCapsule)');
check(glsl.includes('pow(1.0 - t, 1.65)'), 'GLSL 必须按边缘厚度曲线计算厚玻璃曲率折射');
check(glsl.includes('uDispersion'), 'GLSL 必须包含 RGB 棱镜色散');
check(glsl.includes('rim'), 'GLSL 必须包含菲涅尔高光描边');
check(!glsl.includes('backdrop'), 'GLSL 不得依赖/提及 backdrop-filter');

const renderer = read('src/glass/renderer.ts');
check(/material:\s*'clear'/.test(renderer), "DEFAULT_GLASS_OPTIONS 必须 material: 'clear'");
check(/refraction:\s*44\b/.test(renderer), 'DEFAULT_GLASS_OPTIONS 必须 refraction: 44');
check(/dispersion:\s*0\.12\b/.test(renderer), 'DEFAULT_GLASS_OPTIONS 必须 dispersion: 0.12');

const spring = read('src/glass/spring.ts');
check(/SPRING_TAB[^}]*dampingRatio:\s*0\.42/.test(spring), 'Tabs 弹簧必须为 spring 0.42');
check(/SPRING_TAB[^}]*stiffness:\s*420/.test(spring), 'Tabs 弹簧 stiffness 必须为 420');

const components = [
  'src/components/LiquidGlass.tsx',
  'src/components/LiquidTabs.tsx',
  'src/components/LiquidMetaballButton.tsx',
];
for (const rel of components) {
  const src = read(rel);
  check(!src.includes('backdrop-filter') && !src.includes('backdropFilter'),
    `${rel} 严禁使用 CSS backdrop-filter`);
}
const glass = read('src/components/LiquidGlass.tsx');
check(glass.includes('lg-canvas'), 'LiquidGlass 必须包含 WebGL2 折射画布层');
check(glass.includes('lg-content'), 'LiquidGlass 必须包含独立 DOM 文字层');
check(!/<canvas[^>]*>[^<]*<\/canvas>/.test(glass), '文字不得画入折射画布（canvas 必须为空/自闭合）');

// styles.css：backdrop-filter 只允许出现在 .css-frost-card（对照组）规则块内
const css = read('src/styles.css');
for (const block of css.split('}')) {
  if (block.includes('backdrop-filter')) {
    check(block.includes('.css-frost-card'), 'backdrop-filter 只能用于 .css-frost-card 对照组');
  }
}

const app = read('src/App.tsx');
check(app.includes('上半屏') && app.includes('下半屏'), '验证页必须同屏区分上半屏与下半屏');
check(app.includes('CSS 毛玻璃') && app.includes('WebGL2 真液态玻璃'), '验证页必须同时放置 CSS 对照与 WebGL2 真液态玻璃');
check(app.includes('三层防字糊') || app.includes('三层防字糊架构'), '验证页必须说明三层防字糊架构');

// 构建产物存在时，额外确认没有把文字绘制进 WebGL 画布的 API 调用
if (existsSync(join(root, 'dist-single/index.html'))) {
  const single = read('dist-single/index.html');
  check(single.includes('sdRoundBox'), '单文件产物应包含 WebGL2 着色器');
  check(single.includes('fillText('), '构建产物应保留底层 2D Canvas 背景绘制（fillText）');
}

if (failures.length) {
  console.error('静态规范检查失败：');
  for (const f of failures) console.error(' - ' + f);
  process.exit(1);
}
console.log('静态规范检查通过：SDF/色散/菲涅尔/三层防字糊/spring 0.42/无 backdrop-filter 液态组件');
