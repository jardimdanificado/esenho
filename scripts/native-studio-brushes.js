const percent = (name, value) => ({ name, min: 0, max: 100, default: value, unit: '%' });
const count = (name, value, min, max) => ({ name, min, max, default: value, unit: '' });
const load = value => percent('Carga', value);
const mix = value => percent('Mistura na ponta', value);

function tool(name, title, spacing, params, extra = []) {
  return {
    name, title, category: 'Paint', spacing, minRadius: 0.5, maxRadius: 150, strokeContext: true,
    inputs: ['size', 'pressure', 'speed', 'angle', 'opacity', 'spacing', 'params', 'color', 'surface', ...extra],
    params
  };
}

function brush(name, title, flex, spread, cohesion, bundles, ink, pickup) {
  return tool(name, title, 0.05, [load(ink), percent('Flexibilidade', flex), percent('Abertura', spread),
    percent('Coesão capilar', cohesion), count('Feixes de cerdas', bundles, 2, 48), mix(pickup)], ['tilt', 'bristles']);
}

module.exports = [
  brush('rigger', 'Rigger · filete longo', 86, 34, 84, 12, 92, 25),
  brush('filbert', 'Língua de gato · Filbert', 58, 81, 64, 32, 87, 42),
  brush('natural_fan', 'Leque natural', 48, 97, 63, 28, 72, 35),
  brush('worn_flat', 'Trincha desgastada', 32, 94, 26, 38, 63, 38),
  brush('pinstriping', 'Pinstriping · espada', 97, 50, 92, 18, 98, 14),
  brush('rake_brush', 'Pincel pente', 40, 95, 18, 8, 94, 29),
  brush('mop_brush', 'Mop · ponta macia', 69, 91, 78, 36, 100, 48),
  tool('splatter_brush', 'Escova de respingos', 0.24, [load(85), percent('Viscosidade', 40),
    percent('Dispersão', 88), percent('Impulso', 70)]),
  tool('silverpoint', 'Ponta de prata', 0.05, [percent('Depósito de metal', 72), percent('Abrasividade', 61),
    percent('Polimento', 76), percent('Tom metálico', 85)]),
  tool('technical_pen', 'Caneta técnica capilar', 0.07, [load(94), percent('Capilaridade', 65),
    percent('Absorção', 45), mix(7)]),
  tool('sea_sponge', 'Esponja natural', 0.22, [load(83), percent('Porosidade', 66),
    percent('Compressão', 58), mix(53)], ['tilt']),
  tool('screen_squeegee', 'Rodo de serigrafia', 0.06, [load(95), count('Passo da malha (px)', 4, 2, 14),
    percent('Filamentos', 49), mix(23), {name: 'Ângulo do rodo', min: 0, max: 180, default: 73, unit: '°'}]),
  tool('oil_stick', 'Bastão de tinta oleosa', 0.07, [load(84), percent('Maciez', 58),
    percent('Espessura', 44), mix(46)], ['tilt', 'heightMap']),
  tool('pigment_putty', 'Massa pigmentada', 0.08, [load(92), percent('Plasticidade', 78),
    percent('Espessura', 86), mix(68)], ['tilt', 'heightMap'])
];
