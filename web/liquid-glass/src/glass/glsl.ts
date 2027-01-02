/**
 * Liquid Glass —— WebGL2 片元着色器（GLSL ES 3.00）
 *
 * 设计要点（对应需求 4 条规范）：
 * 1. 光学材质：圆角矩形 SDF 计算「厚玻璃」边缘曲率 → 法线 → 折射偏移；
 *    material: clear 时中心完全透出原始背景（不叠灰），边缘加 RGB 色散与菲涅尔高光描边。
 * 2. 交互：uZoom > 1 时作为凸透镜放大镜（Tabs 选中块）；uMode = 1 时按钮 + 图标液滴用
 *    smin（SDF smooth-min）做 Metaball 拉丝融合。
 * 3. 防字糊：本画布只渲染玻璃光学层，绝不绘制任何文字；文字全部在 DOM 顶层。
 * 4. 背景来源：底层 2D Canvas（滚动彩条 / 黑白标尺）作为纹理传入，与实际背景逐像素对应。
 */
export const LIQUID_GLASS_VERT = `#version 300 es
precision highp float;
layout(location = 0) in vec2 aPos;
void main() {
  gl_Position = vec4(aPos, 0.0, 1.0);
}
`;

export const LIQUID_GLASS_FRAG = `#version 300 es
precision highp float;

out vec4 outColor;

uniform sampler2D uBg;
uniform float uDpr;
uniform vec2  uSize;        // 画布 CSS 尺寸
uniform vec2  uOrigin;      // 画布左上角在视口中的 CSS 坐标
uniform vec2  uViewport;    // 背景画布 CSS 尺寸
uniform float uTime;
uniform float uRefraction;  // 折射强度（clear 默认 44，单位 CSS px）
uniform float uDispersion;  // RGB 棱镜色散系数（默认 0.12）
uniform float uRadius;      // 圆角半径（CSS px）
uniform float uBevel;       // 厚玻璃边缘厚度（折射发生区宽度，CSS px）
uniform float uZoom;        // 凸透镜放大倍率：1 = 平板玻璃，>1 = Tabs 放大镜
uniform float uTint;        // 0 = clear（不染色、不发灰）
uniform float uMode;        // 0 = 玻璃板 / 透镜；1 = 按钮 + 图标 Metaball
uniform vec4  uRect;        // 玻璃板：(cx, cy, halfW, halfH)，相对画布中心
uniform vec4  uIcon;        // Metaball 图标：(cx, cy, radius, _)，相对画布中心
uniform float uMerge;       // 液滴融合进度 0..1

// ---------- SDF 基元 ----------
float sdRoundBox(vec2 p, vec2 b, float r) {
  vec2 q = abs(p) - b + r;
  return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float sdCapsule(vec2 p, vec2 a, vec2 b, float r) {
  vec2 pa = p - a;
  vec2 ba = b - a;
  float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-4), 0.0, 1.0);
  return length(pa - ba * h) - r;
}

// 多项式 smooth-min：两个距离场靠近时产生「液态颈部」，即 Metaball 拉丝融合
float smin(float a, float b, float k) {
  if (k < 1e-3) return min(a, b);
  float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
  return mix(b, a, h) - k * h * (1.0 - h);
}

// 场景距离场：平板玻璃 / Tabs 透镜 / Metaball 按钮共用同一套光学管线
float field(vec2 p) {
  float r = clamp(uRadius, 0.0, min(uRect.z, uRect.w));
  float dBtn = sdRoundBox(p - uRect.xy, uRect.zw, r);
  if (uMode < 0.5) return dBtn;

  // 图标水滴 + 按钮本体：smooth-min 直接融成一体
  float dIcon = length(p - uIcon.xy) - uIcon.z;
  float k = mix(1.0, 26.0, uMerge);
  float dPair = mix(min(dBtn, dIcon), smin(dBtn, dIcon, k), smoothstep(0.0, 0.35, uMerge));

  // 图标到按钮左内侧的拉丝桥（胶囊 SDF），随 uMerge 伸长变粗
  vec2 anchor = uRect.xy + vec2(-uRect.z + r * 0.65, 0.0);
  float bridgeR = uIcon.z * (0.22 + 0.66 * uMerge);
  float dBridge = sdCapsule(p, uIcon.xy, anchor, bridgeR);
  float gate = smoothstep(0.04, 0.70, uMerge);
  dBridge += (1.0 - gate) * 140.0;
  return smin(dPair, dBridge, max(k, 7.0 * gate));
}

// 数值梯度：SDF 梯度即「厚玻璃表面」的二维法线
vec2 fieldGrad(vec2 p) {
  float e = 0.75;
  return vec2(
    field(p + vec2(e, 0.0)) - field(p - vec2(e, 0.0)),
    field(p + vec2(0.0, e)) - field(p - vec2(0.0, e))
  );
}

// 由「局部像素坐标 p + 折射偏移 disp」求出背景纹理采样点
vec2 sampleScreen(vec2 p, vec2 disp) {
  if (uZoom > 1.001) {
    // 凸透镜：以中心为轴放大 + 轻微桶形畸变（放大镜边缘弯曲感）
    vec2 rel = p - uRect.xy;
    float r2 = dot(rel, rel) / max(uRect.z * uRect.z, 1.0);
    vec2 lensRel = rel / uZoom * (1.0 + 0.085 * r2);
    return uOrigin + uSize * 0.5 + uRect.xy + lensRel + disp * 0.35;
  }
  return uOrigin + uSize * 0.5 + p + disp;
}

vec3 sampleBg(vec2 p, vec2 disp) {
  vec2 uv = clamp(sampleScreen(p, disp) / uViewport, vec2(0.0), vec2(1.0));
  return texture(uBg, uv).rgb;
}

void main() {
  // local：画布内 CSS 像素坐标（左上为原点，y 向下）
  vec2 local = vec2(gl_FragCoord.x / uDpr, uSize.y - gl_FragCoord.y / uDpr);
  // p：相对画布中心（y 向下），与 uRect/uIcon 约定一致
  vec2 p = local - uSize * 0.5;

  float d = field(p);                            // <0 在玻璃内部
  float coverage = smoothstep(0.85, -0.85, d);   // 1px 抗锯齿
  if (coverage <= 0.001) {
    outColor = vec4(0.0);
    return;
  }

  vec2 n = normalize(fieldGrad(p) + vec2(1e-5, 0.0)); // 向外法线
  float bevel = max(uBevel, 4.0);
  float t = clamp(-d / bevel, 0.0, 1.0);           // 0 = 玻璃边缘，1 = 内部平面
  // 厚玻璃曲率：越靠边缘曲面越陡 → 折射越强；中心 bend=0 完全清透
  // 指数 1.65 + 较宽 bevel（56px）让弯折带清晰可见，同时中心仍保持 1:1 清透
  float bend = pow(1.0 - t, 1.65);
  vec2 inward = -n;

  vec2 disp = inward * uRefraction * bend;

  // RGB 三通道按不同折射率偏移采样 → 棱镜色散彩边
  vec3 col;
  col.r = sampleBg(p, disp * (1.0 + uDispersion)).r;
  col.g = sampleBg(p, disp).g;
  col.b = sampleBg(p, disp * (1.0 - uDispersion)).b;

  // 菲涅尔高光描边：左上主光源 + 缓慢游走的副高光
  float rim = pow(1.0 - t, 2.4);
  vec2 L = normalize(vec2(-0.55, -0.84));
  float facing = max(dot(n, L), 0.0);
  float spec = pow(facing, 6.0) * rim;
  vec2 L2 = normalize(vec2(cos(uTime * 0.7 - 1.1), -0.9));
  float sheen = pow(max(dot(n, L2), 0.0), 10.0) * rim;
  float hair = smoothstep(1.3, 0.0, abs(d + 0.6));
  vec3 rimColor = vec3(0.86, 0.94, 1.0);
  col += rimColor * (rim * 0.10 + spec * 0.75 + sheen * 0.45 + hair * 0.55);

  // material: clear —— 不叠灰、不加底色，仅边缘极轻微提亮
  col = mix(col, col * 1.04 + 0.015, rim * 0.25);
  col = mix(col, vec3(0.85, 0.93, 1.0), uTint * 0.12);

  outColor = vec4(col, coverage);
}
`;
