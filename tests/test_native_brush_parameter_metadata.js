// Hidden controls keep their original native ABI slots and serialized values.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..');
const brushesDir = path.join(root, 'src/plugins/brushes');

// Audit evidence: these setter destinations have no rendering consumer. In four
// cases the read only feeds a dead local/argument (pol_k, sharpness,
// n_filaments, and blackbody_color.char_factor). Keep those slots for old presets.
const hiddenSlots = {
  biomimetic_gecko_setae: [[1, "_param_spatula_spread"]],
  caustic_water_sunlight: [[3, "_param_depth_atten"]],
  cellular_automata_brians_brain: [[2, "_param_firing_glow"], [3, "_param_refractory_hue"]],
  crystal_birefringence_calcite: [[2, "_param_polarize_split"]],
  crystal_growth_dendrite: [[1, "_param_roughness"]],
  dragon_scale_armor: [[1, "_param_relief_depth"], [2, "_param_dorsal_ridge"], [3, "_param_specular"]],
  fractal_lightning: [[2, "_param_intensity"]],
  gravitational_lens_einstein: [[1, "_param_mass_compact"]],
  lichen_symbiosis: [[3, "_param_crust_rough"]],
  liquid_mercury_chrome: [[1, "_param_viscosity"]],
  magma_crust_tectonic: [[2, "_param_crust_rough"], [3, "_param_glow_radiance"]],
  metamaterial_invisibility: [[3, "_param_transparency"]],
  neon_cyber_circuit: [[1, "_param_via_density"]],
  neon_glow: [[3, "g_color_saturation"]],
  plasma_ball_arc: [[3, "_param_touch_hotspot"]],
  quantum_probability_cloud: [[1, "_param_cloud_density"]],
  sand_dune_ripples: [[3, "_param_dune_warmth"]],
  smoke_ring_vortex: [[3, "_param_dissipation"]],
  solar_flare_prominence: [[2, "_param_flux_filaments"], [3, "_param_footpoint_glow"]],
  soundwave_cymatics: [[3, "_param_plate_damping"]],
  superfluid_helium_vortices: [[1, "_param_core_sharpness"]],
  supernova_shockwave: [[0, "_param_shock_sharp"]],
  thermal_pyro: [[2, "_param_char"]],
  xray_radiography_bone: [[1, "_param_tissue_envelope"]],
};

// Original [name, minimum, maximum, default] layout before hiding controls.
const originalLayouts = {
  biomimetic_gecko_setae: [
    ["Setae Density", 20, 100, 75],
    ["Spatula Spread", 10, 100, 60],
    ["Adhesion Grip", 20, 100, 85],
    ["Shear Rake Angle", 0, 60, 30],
  ],
  caustic_water_sunlight: [
    ["Wave Frequency", 20, 120, 60],
    ["Focus Sharpness", 20, 100, 75],
    ["Prism Dispersion", 0, 100, 65],
    ["Deep Water Attenuation", 10, 100, 70],
  ],
  cellular_automata_brians_brain: [
    ["Simulation Steps", 1, 5, 2],
    ["Spark Injection", 10, 100, 75],
    ["Firing Glow", 20, 100, 90],
    ["Refractory Hue", 0, 100, 50],
  ],
  crystal_birefringence_calcite: [
    ["Ray Split Distance", 2, 30, 12],
    ["Optic Axis Angle", 0, 180, 45],
    ["Polarization Split", 10, 100, 80],
    ["Cleavage Gloss", 10, 100, 65],
  ],
  crystal_growth_dendrite: [
    ["Branch Density", 2, 8, 5],
    ["Facet Sharpness", 10, 100, 65],
    ["Ice Opacity", 20, 100, 85],
    ["Prism Shimmer", 0, 100, 70],
  ],
  dragon_scale_armor: [
    ["Scale Pitch", 6, 28, 12],
    ["3D Relief Depth", 20, 100, 75],
    ["Dorsal Ridge", 10, 100, 70],
    ["Reptilian Sheen", 10, 100, 60],
  ],
  fractal_lightning: [
    ["Voltage Branching", 1, 10, 5],
    ["Arc Jitter / Chaos", 10, 100, 65],
    ["Core Intensity", 20, 100, 90],
    ["Ground Attraction", 0, 100, 70],
  ],
  gravitational_lens_einstein: [
    ["Einstein Radius", 10, 100, 55],
    ["Mass Compactness", 20, 100, 75],
    ["Photon Sphere Glow", 10, 100, 80],
    ["Gravitational Redshift", 0, 100, 65],
  ],
  lichen_symbiosis: [
    ["Lobe Scale", 4, 24, 10],
    ["Algal Vibrance", 20, 100, 75],
    ["Apothecia Discs", 0, 100, 50],
    ["Cortex Texture", 10, 100, 65],
  ],
  liquid_mercury_chrome: [
    ["Reflectivity", 30, 100, 90],
    ["Meniscus Bulge", 10, 100, 65],
    ["Fresnel Rim", 10, 100, 80],
    ["Horizon Contrast", 10, 100, 75],
  ],
  magma_crust_tectonic: [
    ["Fissure Width", 20, 100, 60],
    ["Magma Heat", 20, 100, 85],
    ["Crust Roughness", 10, 100, 70],
    ["Glow Radiance", 10, 100, 75],
  ],
  metamaterial_invisibility: [
    ["Cloaking Radius", 20, 100, 65],
    ["Negative Index N", 10, 100, 75],
    ["Evanescent Glow", 10, 100, 80],
    ["Transmittance", 30, 100, 90],
  ],
  neon_cyber_circuit: [
    ["Trace Width", 1, 5, 2],
    ["Via Pad Density", 10, 100, 65],
    ["Neon Radiance", 20, 100, 85],
    ["Grid Pitch", 4, 16, 8],
  ],
  neon_glow: [
    ["Core Intensity", 20, 100, 80],
    ["Glow Spread", 10, 100, 50],
    ["Additive Luminosity", 20, 100, 75],
    ["Color Saturation", 20, 100, 90],
  ],
  plasma_ball_arc: [
    ["Streamer Count", 2, 12, 6],
    ["Filament Jitter", 10, 100, 70],
    ["Electrode Glow", 20, 100, 85],
    ["Touch Hotspot", 10, 100, 80],
  ],
  quantum_probability_cloud: [
    ["Orbital Type (0=s,1=p,2=d,3=hyb)", 0, 3, 2],
    ["Cloud Density", 20, 100, 75],
    ["Stochastic Hits", 0, 100, 40],
    ["Phase Glow", 10, 100, 80],
  ],
  sand_dune_ripples: [
    ["Ripple Pitch", 4, 24, 10],
    ["Slope Relief", 20, 100, 75],
    ["Grain Texture", 10, 100, 60],
    ["Dune Warmth", 20, 100, 80],
  ],
  smoke_ring_vortex: [
    ["Ring Diameter", 20, 100, 60],
    ["Torus Thickness", 10, 80, 35],
    ["Vortex Swirl", 10, 100, 75],
    ["Dissipation", 10, 100, 50],
  ],
  solar_flare_prominence: [
    ["Loop Arch Height", 20, 150, 80],
    ["Plasma Heat", 20, 100, 90],
    ["Flux Filaments", 2, 12, 6],
    ["Footpoint Kernel", 20, 100, 85],
  ],
  soundwave_cymatics: [
    ["Harmonic Mode M", 1, 8, 3],
    ["Harmonic Mode N", 1, 8, 5],
    ["Nodal Sharpness", 20, 100, 80],
    ["Plate Damping", 10, 100, 65],
  ],
  superfluid_helium_vortices: [
    ["Vortex Lattice Pitch", 6, 28, 12],
    ["Singularity Sharpness", 20, 100, 85],
    ["Quantum Circulation", 10, 100, 70],
    ["Condensate Coherence", 20, 100, 80],
  ],
  supernova_shockwave: [
    ["Shock Sharpness", 20, 100, 80],
    ["RT Instability Fingers", 4, 24, 12],
    ["Ejecta Turbulence", 10, 100, 65],
    ["Synchrotron Glow", 10, 100, 75],
  ],
  thermal_pyro: [
    ["Ignition Heat", 20, 100, 80],
    ["Heat Diffusion", 10, 100, 60],
    ["Carbon Charring", 10, 100, 70],
    ["Ember Sparks", 0, 100, 75],
  ],
  xray_radiography_bone: [
    ["Bone Radiopacity", 20, 100, 85],
    ["Soft Tissue Envelope", 10, 100, 60],
    ["Emulsion Grain", 0, 100, 45],
    ["Fluoroscopy Invert", 0, 1, 0],
  ],
};

function readInfo(source) {
  const match = source.match(/w_brush_get_info\s*\([^)]*\)\s*\{[\s\S]*?return\s*([\s\S]*?);/);
  assert.ok(match, 'Brush must declare its native metadata');
  const literals = match[1].match(/"(?:\\.|[^"\\])*"/g);
  return JSON.parse(literals.map(literal => JSON.parse(literal)).join(''));
}

let hiddenCount = 0;
let parameterCount = 0;
const seen = new Set();
function checkInfo(name, info, source = '') {
  seen.add(name);
  const params = info.params || [];
  const slots = hiddenSlots[name] || [];
  if (originalLayouts[name]) {
    assert.deepEqual(params.map(param => [param.name, param.min, param.max, param.default]),
      originalLayouts[name], `${name}: native parameter layout must stay compatible`);
  }
  for (const [index, variable] of slots) {
    assert.match(source, new RegExp(`case\\s+${index}\\s*:\\s*${variable}\\s*=`),
      `${name}: keep setter ${index} for stored parameter ${variable}`);
  }
  params.forEach((param, index) => {
    const expected = slots.some(([slot]) => slot === index);
    assert.equal(param.hidden === true, expected,
      `${name}[${index}] ${param.name}: only confirmed unused controls may be hidden`);
    if (expected) hiddenCount++;
    parameterCount++;
  });
}

for (const file of fs.readdirSync(brushesDir).filter(file => file.endsWith('.c')).sort()) {
  const name = path.basename(file, '.c');
  const source = fs.readFileSync(path.join(brushesDir, file), 'utf8');
  let info = readInfo(source);
  const manifest = path.join(brushesDir, `${name}.brush.json`);
  if (fs.existsSync(manifest)) info = { ...info, ...JSON.parse(fs.readFileSync(manifest, 'utf8')) };
  checkInfo(name, info, source);
}
for (const info of require('../scripts/native-studio-brushes')) checkInfo(info.name, info);
for (const name of Object.keys(hiddenSlots)) assert.ok(seen.has(name), `${name}: missing brush`);
assert.equal(hiddenCount, 29, 'All confirmed unused controls must retain their hidden slots');
console.log(`Validated ${hiddenCount} hidden slots across ${seen.size} brushes and ${parameterCount} parameters`);
