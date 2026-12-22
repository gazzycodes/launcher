// Writes the values the Kotlin engine must match: node mockup/golden.js > core/src/test/resources/golden.tsv
const fs = require('fs'), path = require('path');
const load = f => fs.readFileSync(path.join(__dirname, f), 'utf8').replace(/if \(typeof module[^\n]*/, '');
const { Engine, Layouts } = new Function(load('engine.js') + load('layouts.js') + 'return {Engine,Layouts}')();
const hex = h => h.slice(1), n = v => (Math.round(v * 100) / 100 + 0).toFixed(2), out = [];
for (let i = 0; i < 400; i++) {
  const r = (k, m) => Math.floor(Engine.noise(i, 77, k) * m), pins = {};
  if (i % 3 === 0) pins.layout = r(5, 11); if (i % 4 === 0) pins.palette = r(6, 24); if (i % 5 === 0) pins.clock = r(7, 7); if (i % 7 === 0) { pins.iconSize = 20 + r(8, 26); pins.textSize = 24 + r(9, 20); pins.labels = r(10, 2); }
  const k = { d: r(1, 128), e: r(2, 128), s: r(3, 128), seed: r(4, 65536), pins }, q = Engine.derive(k), a = Layouts.arrange(q, 412, 892 - (i % 3) * 70, 6 + i % 20, 48, 40);
  const box = b => b ? [b.x, b.y, b.w, b.h].map(n).join(',') : '-', arr = b => b ? b.map(n).join(',') : '-', lab = l => l ? [n(l.x), n(l.y), n(l.f), l.a].join(',') : '-';
  out.push([k.d, k.e, k.s, k.seed, Engine.PINS.filter(p => pins[p] != null).map(p => p + '=' + pins[p]).join(',') || '-', Engine.encode(k),
    [q.layout, q.palette, q.font, q.wall, q.icon, q.clock].join(','), [q.bg, q.ink, q.accent, q.second, q.muted, q.surface, q.wash, ...q.spectrum].map(hex).join(','),
    [q.shape.r, q.shape.c, q.shape.round, q.stroke, q.living, q.ms, q.bounce].map(n).join(','), box(a.clock), a.widgets.map(w => w.t + ':' + box(w)).join(';'),
    a.apps.map(s => box(s) + '/' + (s.plate ? 1 : 0) + '/' + (s.glyph ? n(s.glyph[2]) : '-') + '/' + lab(s.name)).join(';')].join('\t'));
}
console.log(out.join('\n'));
