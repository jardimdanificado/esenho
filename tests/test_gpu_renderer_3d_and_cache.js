const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');

const { EsenhoGPURenderer } = require('../src/gpu/gpu_renderer.js');
const Shaders = require('../src/gpu/shaders.js');

globalThis.EsenhoGPU_Shaders = Shaders;

function createMockWebGL2() {
  const calls = {
    texStorage2D: 0,
    texSubImage2D: 0,
    texImage2D: 0,
    drawElements: 0,
    drawArrays: 0,
    enableDepthTest: 0,
    disableDepthTest: 0,
    activeTextures: [],
    boundTextures: []
  };

  let nextId = 1;
  const gl = {
    VERTEX_SHADER: 0x8b31,
    FRAGMENT_SHADER: 0x8b30,
    COMPILE_STATUS: 0x8b81,
    LINK_STATUS: 0x8b82,
    ARRAY_BUFFER: 0x8892,
    ELEMENT_ARRAY_BUFFER: 0x8893,
    STATIC_DRAW: 0x88e4,
    DYNAMIC_DRAW: 0x88e8,
    FLOAT: 0x1406,
    UNSIGNED_BYTE: 0x1401,
    UNSIGNED_SHORT: 0x1403,
    UNSIGNED_INT: 0x1405,
    TEXTURE_2D: 0x0de1,
    TEXTURE0: 0x84c0,
    TEXTURE1: 0x84c1,
    TEXTURE2: 0x84c2,
    RGBA: 0x1908,
    RGBA8: 0x8058,
    DEPTH_COMPONENT24: 0x81a6,
    DEPTH_ATTACHMENT: 0x8d00,
    COLOR_ATTACHMENT0: 0x8ce0,
    FRAMEBUFFER: 0x8d40,
    RENDERBUFFER: 0x8d41,
    TEXTURE_WRAP_S: 0x2802,
    TEXTURE_WRAP_T: 0x2803,
    TEXTURE_MIN_FILTER: 0x2801,
    TEXTURE_MAG_FILTER: 0x2800,
    CLAMP_TO_EDGE: 0x812f,
    NEAREST: 0x2600,
    LINEAR: 0x2601,
    TRIANGLES: 0x0004,
    COLOR_BUFFER_BIT: 0x4000,
    DEPTH_BUFFER_BIT: 0x0100,
    DEPTH_TEST: 0x0b71,
    CULL_FACE: 0x0b44,
    LESS: 0x0201,
    BACK: 0x0405,
    UNPACK_ROW_LENGTH: 0x0cf2,
    UNPACK_SKIP_PIXELS: 0x0cf4,
    UNPACK_SKIP_ROWS: 0x0cf3,

    createShader: () => ({ id: nextId++ }),
    shaderSource: () => {},
    compileShader: () => {},
    getShaderParameter: () => true,
    getShaderInfoLog: () => '',
    createProgram: () => ({ id: nextId++ }),
    attachShader: () => {},
    linkProgram: () => {},
    getProgramParameter: () => true,
    getProgramInfoLog: () => '',
    getUniformLocation: (_prog, name) => ({ name }),
    createVertexArray: () => ({ id: nextId++ }),
    deleteVertexArray: () => {},
    bindVertexArray: () => {},
    createBuffer: () => ({ id: nextId++ }),
    deleteBuffer: () => {},
    bindBuffer: () => {},
    bufferData: () => {},
    enableVertexAttribArray: () => {},
    vertexAttribPointer: () => {},
    vertexAttribDivisor: () => {},
    createTexture: () => ({ id: nextId++ }),
    deleteTexture: () => {},
    bindTexture: (_t, tex) => { calls.boundTextures.push(tex); },
    activeTexture: (unit) => { calls.activeTextures.push(unit); },
    texStorage2D: () => { calls.texStorage2D++; },
    texSubImage2D: () => { calls.texSubImage2D++; },
    texImage2D: () => { calls.texImage2D++; },
    texParameteri: () => {},
    pixelStorei: () => {},
    createFramebuffer: () => ({ id: nextId++ }),
    deleteFramebuffer: () => {},
    bindFramebuffer: () => {},
    framebufferTexture2D: () => {},
    createRenderbuffer: () => ({ id: nextId++ }),
    deleteRenderbuffer: () => {},
    bindRenderbuffer: () => {},
    renderbufferStorage: () => {},
    framebufferRenderbuffer: () => {},
    viewport: () => {},
    clearColor: () => {},
    clear: () => {},
    useProgram: () => {},
    uniform1i: () => {},
    uniform1f: () => {},
    uniform2f: () => {},
    uniform3f: () => {},
    uniform4f: () => {},
    uniformMatrix3fv: () => {},
    uniformMatrix4fv: () => {},
    enable: (cap) => { if (cap === 0x0b71) calls.enableDepthTest++; },
    disable: (cap) => { if (cap === 0x0b71) calls.disableDepthTest++; },
    depthFunc: () => {},
    cullFace: () => {},
    drawArrays: () => { calls.drawArrays++; },
    drawElements: () => { calls.drawElements++; }
  };

  const canvas = {
    width: 800,
    height: 600,
    getContext: (kind) => (kind === 'webgl2' ? gl : null)
  };
  return { canvas, gl, calls };
}

test('WASM w_layer_get_epoch tracks per-layer dirty state independently', async () => {
  const wasmBytes = fs.readFileSync(path.join(__dirname, '..', 'plugins', 'canvas.wasm'));
  const memory = new WebAssembly.Memory({ initial: 1024, maximum: 32768 });
  const { instance } = await WebAssembly.instantiate(wasmBytes, {
    env: {
      memory,
      sinf: Math.sin,
      cosf: Math.cos,
      tanf: Math.tan,
      atan2f: Math.atan2,
      sqrtf: Math.sqrt,
      powf: Math.pow,
      expf: Math.exp,
      logf: Math.log,
      floorf: Math.floor,
      ceilf: Math.ceil,
      roundf: Math.round,
      fmodf: (a, b) => a % b,
      fabsf: Math.abs
    }
  });

  const ex = instance.exports;
  assert.equal(typeof ex.w_layer_get_epoch, 'function');
  ex.w_resize(64, 64);

  const l3Before = ex.w_layer_get_epoch(3);
  const l4 = ex.w_layer_create(64, 64);
  const l4Before = ex.w_layer_get_epoch(l4);

  // Paint on layer 3 only
  ex.w_layer_select(3);
  ex.w_brush_stroke(0, 10, 10, 20, 20, 0xff00ff00, 0);

  const l3After = ex.w_layer_get_epoch(3);
  const l4After = ex.w_layer_get_epoch(l4);

  assert.ok(l3After > l3Before, 'active layer epoch should increment after stroke');
  assert.equal(l4After, l4Before, 'untouched layer epoch must stay unchanged');

  ex.w_invalidate_layers();
  assert.ok(ex.w_layer_get_epoch(l4) > l4After, 'w_invalidate_layers bumps all active layers');
});

test('EsenhoGPURenderer skips unchanged layer uploads and executes 3D pass with live layer texture', () => {
  const { canvas, calls } = createMockWebGL2();
  const gpu = new EsenhoGPURenderer(canvas);
  assert.equal(gpu.init(), true);
  assert.ok(gpu.mesh3DProgram, '3D mesh program should compile');

  const memBuf = new ArrayBuffer(64 * 64 * 4 * 3);
  let globalEpoch = 1;
  const layerEpochs = { 0: 1, 1: 1 };
  const host = {
    canvasActor: {
      memory: { buffer: memBuf },
      exports: {
        w_get_layer_epoch: () => globalEpoch,
        w_layer_get_epoch: (id) => layerEpochs[id],
        w_layer_get_order_count: () => 2,
        w_layer_get_order: (i) => i,
        w_layer_get_visible: () => 1,
        w_layer_get_opacity: () => 255,
        w_layer_get_width: () => 64,
        w_layer_get_height: () => 64,
        w_layer_get_x: () => 0,
        w_layer_get_y: () => 0,
        w_layer_get_blend_mode: () => 0,
        w_layer_get_clipping: () => 0,
        w_layer_get_pixels: (id) => (id + 1) * 64 * 64 * 4
      }
    }
  };

  // Initial composite uploads both layers (2 texSubImage2D calls) using texStorage2D (0 texImage2D)
  gpu.compositeLayersGPU(host, 64, 64);
  assert.equal(calls.texImage2D, 0, 'should use texStorage2D instead of texImage2D');
  assert.ok(calls.texStorage2D >= 4, 'FBOs + layers should use immutable texStorage2D');
  assert.equal(calls.texSubImage2D, 2);

  // Only layer 1 changes -> only 1 texSubImage2D upload!
  globalEpoch++;
  layerEpochs[1]++;
  gpu.compositeLayersGPU(host, 64, 64);
  assert.equal(calls.texSubImage2D, 3, 'unchanged layer 0 must not be re-uploaded');

  // 3D pass using layer 1's live GPU texture
  const verts = new Float32Array([
    0, 1, 0, 0, 0, 1, 0.5, 0,
    -1, -1, 0, 0, 0, 1, 0, 1,
    1, -1, 0, 0, 0, 1, 1, 1
  ]);
  const indices = new Uint16Array([0, 1, 2]);
  const mesh = gpu.createMesh3D(verts, indices);
  assert.ok(mesh);

  const m4 = new Float32Array([1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]);
  const m3 = new Float32Array([1, 0, 0, 0, 1, 0, 0, 0, 1]);

  assert.equal(gpu.begin3DPass(256, 256), true);
  gpu.drawMesh3D(mesh, { mvp: m4, model: m4, normalMat: m3, layerId: 1, shadingMode: 1 });
  const tex3d = gpu.end3DPass();

  assert.ok(tex3d, 'end3DPass returns rendered 3D FBO texture');
  assert.equal(calls.drawElements, 1);
  assert.equal(calls.enableDepthTest, 1);
  assert.equal(calls.disableDepthTest, 1);
  assert.ok(calls.boundTextures.includes(gpu.layerTextures.get(1).texture), '3D mesh binds live 2D layer texture');

  mesh.dispose();
});
