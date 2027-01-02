import { LIQUID_GLASS_FRAG, LIQUID_GLASS_VERT } from './glsl';

export type GlassMode = 'plate' | 'metaball';

export interface GlassOptions {
  mode: GlassMode;
  /** material: clear —— 不染色、中心不发灰 */
  material: 'clear';
  /** 折射强度（CSS px），clear 默认 44 */
  refraction: number;
  /** RGB 棱镜色散系数 */
  dispersion: number;
  /** 圆角半径（CSS px） */
  radius: number;
  /** 厚玻璃边缘折射区宽度（CSS px） */
  bevel: number;
  /** 凸透镜放大倍率，>1 用于 Tabs 选中块 */
  lensZoom: number;
  /** 0 = clear */
  tint: number;
  /** Metaball：按钮本体中心 / 半宽高（相对画布中心，CSS px） */
  buttonCenter: [number, number];
  buttonHalf: [number, number];
  /** Metaball：图标水滴中心 / 半径 */
  iconCenter: [number, number];
  iconRadius: number;
  /** Metaball：融合进度 0..1 */
  merge: number;
}

export const DEFAULT_GLASS_OPTIONS: GlassOptions = {
  mode: 'plate',
  material: 'clear',
  refraction: 44,
  dispersion: 0.12,
  radius: 28,
  bevel: 26,
  lensZoom: 1,
  tint: 0,
  buttonCenter: [0, 0],
  buttonHalf: [100, 30],
  iconCenter: [-140, 0],
  iconRadius: 20,
  merge: 0,
};

function compileShader(gl: WebGL2RenderingContext, type: number, src: string): WebGLShader {
  const shader = gl.createShader(type);
  if (!shader) throw new Error('createShader failed');
  gl.shaderSource(shader, src);
  gl.compileShader(shader);
  if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) {
    const log = gl.getShaderInfoLog(shader) ?? 'unknown shader error';
    gl.deleteShader(shader);
    throw new Error(`shader compile failed: ${log}`);
  }
  return shader;
}

/**
 * 单个液态玻璃表面对应的 WebGL2 渲染器。
 * 只负责光学层：上传底层背景纹理 → 片元着色器按 SDF 折射/色散/菲涅尔输出，
 * 不绘制文字、不触碰 DOM 文本层。
 */
export class GlassRenderer {
  readonly canvas: HTMLCanvasElement;
  ok = false;
  private gl: WebGL2RenderingContext | null = null;
  private program: WebGLProgram | null = null;
  private vao: WebGLVertexArrayObject | null = null;
  private quadBuffer: WebGLBuffer | null = null;
  private texture: WebGLTexture | null = null;
  private uniforms = new Map<string, WebGLUniformLocation | null>();
  private options: GlassOptions = { ...DEFAULT_GLASS_OPTIONS };
  private contextLost = false;
  private disposed = false;

  constructor(canvas: HTMLCanvasElement) {
    this.canvas = canvas;
    canvas.addEventListener('webglcontextlost', this.onContextLost, false);
    canvas.addEventListener('webglcontextrestored', this.onContextRestored, false);
    this.init();
  }

  private onContextLost = (event: Event): void => {
    event.preventDefault();
    this.contextLost = true;
    this.ok = false;
  };

  private onContextRestored = (): void => {
    if (this.disposed) return;
    this.contextLost = false;
    this.init();
  };

  private init(): void {
    const gl = this.canvas.getContext('webgl2', {
      alpha: true,
      antialias: false,
      depth: false,
      stencil: false,
      premultipliedAlpha: false,
      preserveDrawingBuffer: false,
      powerPreference: 'high-performance',
    });
    if (!gl) {
      this.ok = false;
      return;
    }
    this.gl = gl;
    try {
      const vs = compileShader(gl, gl.VERTEX_SHADER, LIQUID_GLASS_VERT);
      const fs = compileShader(gl, gl.FRAGMENT_SHADER, LIQUID_GLASS_FRAG);
      const program = gl.createProgram();
      if (!program) throw new Error('createProgram failed');
      gl.attachShader(program, vs);
      gl.attachShader(program, fs);
      gl.linkProgram(program);
      gl.deleteShader(vs);
      gl.deleteShader(fs);
      if (!gl.getProgramParameter(program, gl.LINK_STATUS)) {
        const log = gl.getProgramInfoLog(program) ?? 'unknown link error';
        gl.deleteProgram(program);
        throw new Error(`shader link failed: ${log}`);
      }
      if (this.program) gl.deleteProgram(this.program);
      this.program = program;

      // 全屏两个三角形
      const vao = gl.createVertexArray();
      const buf = gl.createBuffer();
      gl.bindVertexArray(vao);
      gl.bindBuffer(gl.ARRAY_BUFFER, buf);
      gl.bufferData(
        gl.ARRAY_BUFFER,
        new Float32Array([-1, -1, 1, -1, -1, 1, -1, 1, 1, -1, 1, 1]),
        gl.STATIC_DRAW,
      );
      gl.enableVertexAttribArray(0);
      gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0);
      gl.bindVertexArray(null);
      this.vao = vao;
      this.quadBuffer = buf;

      const tex = gl.createTexture();
      gl.bindTexture(gl.TEXTURE_2D, tex);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
      this.texture = tex;

      this.uniforms.clear();
      const names = [
        'uBg',
        'uDpr',
        'uSize',
        'uOrigin',
        'uViewport',
        'uTime',
        'uRefraction',
        'uDispersion',
        'uRadius',
        'uBevel',
        'uZoom',
        'uTint',
        'uMode',
        'uRect',
        'uIcon',
        'uMerge',
      ];
      for (const name of names) this.uniforms.set(name, gl.getUniformLocation(program, name));
      this.ok = true;
    } catch (err) {
      console.error('[LiquidGlass] WebGL2 init failed:', err);
      this.ok = false;
    }
  }

  setOptions(partial: Partial<GlassOptions>): void {
    this.options = { ...this.options, ...partial };
  }

  render(bgCanvas: HTMLCanvasElement, timeMs: number): void {
    const gl = this.gl;
    if (!gl || !this.ok || this.contextLost || !this.program || !this.vao) return;

    const cssW = this.canvas.clientWidth;
    const cssH = this.canvas.clientHeight;
    if (cssW < 1 || cssH < 1) return;
    const bgW = bgCanvas.clientWidth;
    const bgH = bgCanvas.clientHeight;
    if (bgW < 1 || bgH < 1) return;

    const rect = this.canvas.getBoundingClientRect();
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const pw = Math.max(1, Math.round(cssW * dpr));
    const ph = Math.max(1, Math.round(cssH * dpr));
    if (this.canvas.width !== pw || this.canvas.height !== ph) {
      this.canvas.width = pw;
      this.canvas.height = ph;
    }

    gl.viewport(0, 0, pw, ph);
    gl.disable(gl.BLEND);
    gl.clearColor(0, 0, 0, 0);
    gl.clear(gl.COLOR_BUFFER_BIT);
    gl.useProgram(this.program);
    gl.bindVertexArray(this.vao);

    gl.activeTexture(gl.TEXTURE0);
    gl.bindTexture(gl.TEXTURE_2D, this.texture);
    gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, false);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, bgCanvas);

    const o = this.options;
    const u = (name: string): WebGLUniformLocation | null => this.uniforms.get(name) ?? null;
    gl.uniform1i(u('uBg'), 0);
    gl.uniform1f(u('uDpr'), dpr);
    gl.uniform2f(u('uSize'), cssW, cssH);
    gl.uniform2f(u('uOrigin'), rect.left, rect.top);
    gl.uniform2f(u('uViewport'), bgW, bgH);
    gl.uniform1f(u('uTime'), timeMs / 1000);
    gl.uniform1f(u('uRefraction'), o.refraction);
    gl.uniform1f(u('uDispersion'), o.dispersion);
    gl.uniform1f(u('uZoom'), o.lensZoom);
    gl.uniform1f(u('uTint'), o.tint);

    if (o.mode === 'metaball') {
      const r = Math.min(o.radius, Math.min(o.buttonHalf[0], o.buttonHalf[1]));
      gl.uniform1f(u('uMode'), 1);
      gl.uniform1f(u('uRadius'), r);
      gl.uniform1f(u('uBevel'), o.bevel);
      gl.uniform4f(
        u('uRect'),
        o.buttonCenter[0],
        o.buttonCenter[1],
        Math.max(1, o.buttonHalf[0] - 0.5),
        Math.max(1, o.buttonHalf[1] - 0.5),
      );
      gl.uniform4f(u('uIcon'), o.iconCenter[0], o.iconCenter[1], o.iconRadius, 0);
      gl.uniform1f(u('uMerge'), Math.min(1, Math.max(0, o.merge)));
    } else {
      const halfW = cssW / 2 - 0.5;
      const halfH = cssH / 2 - 0.5;
      gl.uniform1f(u('uMode'), 0);
      gl.uniform1f(u('uRadius'), Math.max(0, Math.min(o.radius, Math.min(halfW, halfH))));
      gl.uniform1f(u('uBevel'), o.bevel);
      gl.uniform4f(u('uRect'), 0, 0, halfW, halfH);
      gl.uniform4f(u('uIcon'), 0, 0, 0, 0);
      gl.uniform1f(u('uMerge'), 0);
    }

    gl.drawArrays(gl.TRIANGLES, 0, 6);
    gl.bindVertexArray(null);
  }

  dispose(): void {
    this.disposed = true;
    this.canvas.removeEventListener('webglcontextlost', this.onContextLost);
    this.canvas.removeEventListener('webglcontextrestored', this.onContextRestored);
    const gl = this.gl;
    if (gl) {
      if (this.program) gl.deleteProgram(this.program);
      if (this.vao) gl.deleteVertexArray(this.vao);
      if (this.quadBuffer) gl.deleteBuffer(this.quadBuffer);
      if (this.texture) gl.deleteTexture(this.texture);
      gl.getExtension('WEBGL_lose_context')?.loseContext();
    }
    this.gl = null;
    this.program = null;
    this.vao = null;
    this.quadBuffer = null;
    this.texture = null;
    this.ok = false;
  }
}
