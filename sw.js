const CACHE_NAME = 'esenho-v0.19.49';

const PRECACHE_ASSETS = [
  './',
  './index.html',
  './studio.html',
  './painter.html',
  './manifest.webmanifest',
  './icon.svg',
  './vendor/dockview-core.js',
  './src/version.js',
  './src/script/esenho_sdk.js',
  './src/script/command_bus.js',
  './src/script/memory_bridge.js',
  './src/script/hook_registry.js',
  './src/script/domains/raster_domain.js',
  './src/script/domains/vector_domain.js',
  './src/script/domains/anim_domain.js',
  './src/script/domains/audio_domain.js',
  './src/script/domains/ui_domain.js',
  './src/anim/animator_engine.js',
  './src/anim/dopesheet.js',
  './src/anim/dopesheet_ui.js',
  './src/anim/gif_encoder.js',
  './src/anim/webm_muxer.js',
  './src/anim/raster_animator.js',
  './src/anim/raster_animator_ui.js',
  './data.json',
  './src/project_store.js',
  './src/resource_registry.js',
  './src/asset_bundle.js',
  './src/brush_fill_engine.js',
  './src/gpu/shaders.js',
  './src/gpu/gpu_renderer.js',
  './src/color_studio.js',
  './src/esenho.js',
  './src/svg/svg_boolean.js',
  './src/svg/svg_rigging.js',
  './src/svg/svg_engine.js',
  './src/svg/quadro_svg_renderer.js',
  './src/host-browser.js',
  './src/image_io.js',
  './plugins/canvas.wasm',
  './plugins/manifest.json',
  './plugins/bloom.wasm',
  './plugins/blur.wasm',
  './plugins/brightness.wasm',
  './plugins/chromatic.wasm',
  './plugins/contrast.wasm',
  './plugins/dither.wasm',
  './plugins/duotone.wasm',
  './plugins/edge.wasm',
  './plugins/emboss.wasm',
  './plugins/fisheye.wasm',
  './plugins/frosted_glass.wasm',
  './plugins/glitch.wasm',
  './plugins/grayscale.wasm',
  './plugins/halftone_dot.wasm',
  './plugins/invert.wasm',
  './plugins/kaleidoscope.wasm',
  './plugins/kuwahara.wasm',
  './plugins/noise.wasm',
  './plugins/pixelate.wasm',
  './plugins/ripple.wasm',
  './plugins/scanline.wasm',
  './plugins/sepia.wasm',
  './plugins/sharpen.wasm',
  './plugins/solarize.wasm',
  './plugins/swirl.wasm',
  './plugins/thermal.wasm',
  './plugins/threshold.wasm',
  './plugins/vignette.wasm',
  './plugins/water_foam.wasm',
  './plugins/brushes/manifest.json',
  './plugins/brushes/ballpoint_pen.wasm',
  './plugins/brushes/rollerball_pen.wasm',
  './plugins/brushes/fountain_pen.wasm',
  './plugins/brushes/sumi_ink.wasm',
  './plugins/brushes/sign_painter.wasm',
  './plugins/brushes/graphite_grade.wasm',
  './plugins/brushes/graphite_side.wasm',
  './plugins/brushes/blending_stump.wasm',
  './plugins/brushes/kneaded_eraser.wasm',
  './plugins/brushes/worn_crayon.wasm',
  './plugins/brushes/powder_pastel.wasm',
  './plugins/brushes/impasto_oil.wasm',
  './plugins/brushes/impasto_knife.wasm',
  './plugins/brushes/double_load.wasm',
  './plugins/brushes/skinny_cap.wasm',
  './plugins/brushes/fat_cap.wasm',
  './plugins/brushes/calligraphy_cap.wasm',
  './plugins/brushes/studio_airbrush.wasm',
  './plugins/brushes/chisel_marker.wasm',
  './plugins/brushes/dry_marker.wasm',
  './plugins/brushes/poster_marker.wasm',
  './plugins/brushes/gravity_drip.wasm',
  './plugins/brushes/drying_pigment.wasm',
  './plugins/brushes/height_relief.wasm'
];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) => {
      return cache.addAll(PRECACHE_ASSETS);
    }).then(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((cacheNames) => {
      return Promise.all(
        cacheNames
          .filter((name) => name !== CACHE_NAME)
          .map((name) => caches.delete(name))
      );
    }).then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', (event) => {
  const req = event.request;
  if (req.method !== 'GET') return;

  const url = new URL(req.url);

  // Ignore non-http / non-same-origin requests unless relative
  if (url.origin !== self.location.origin) return;

  // Network-first strategy for all resources with Cache fallback
  event.respondWith(
    fetch(req)
      .then((networkRes) => {
        if (networkRes && networkRes.status === 200) {
          const resClone = networkRes.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(req, resClone));
        }
        return networkRes;
      })
      .catch(() => {
        return caches.match(req).then((cached) => {
          if (cached) return cached;
          if (req.mode === 'navigate') {
            return caches.match('./index.html');
          }
          return null;
        });
      })
  );
});

