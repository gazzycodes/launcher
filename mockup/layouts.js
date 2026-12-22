// Where everything goes. arrange(look, W, H, count, top, bottom) -> boxes in dp. Pure, like the engine.
// Every app slot has the same parts (plate, glyph, name, meta), so any layout can fly into any other.
const Layouts = (() => {
  const { clamp, lerp } = Engine, R = Math.round;
  const icon = (x, y, s, name, o) => ({ x: x - s / 2, y: y - s / 2, w: s, h: s, plate: [0, 0, s, s], glyph: [s * .24, s * .24, s * .52], name: name ? { x: s / 2, y: s + 5, f: name, a: 'm', w: s + 26 } : null, ...o });

  function whisper(L) {
    const n = Math.min(L.n, R(lerp(4, 7, clamp(L.d * 4)))), f = lerp(27, 36, L.e) * L.ts, rh = f * 1.62, m = 30, right = L.rand(11, 0) > .62;
    const y0 = L.H - L.bot - n * rh - 14, a = right ? 'e' : 's';
    return { clock: { x: m, y: L.top + L.H * .05, w: L.W - 2 * m, h: L.H * .12, a }, widgets: [{ t: 'date', x: m, y: L.top + L.H * .05 + L.H * .125 * Math.max(1, L.clockSize) + 6, w: L.W - 2 * m, h: 20, a }],
      apps: range(n).map(i => ({ x: m, y: y0 + i * rh, w: L.W - 2 * m, h: rh, plate: null, glyph: null, name: { x: right ? L.W - 2 * m : 0, y: rh / 2 - f * .6, f, a, w: L.W - 2 * m, big: 1 } })) };
  }
  function horizon(L) {
    const n = Math.min(L.n, 5), s = lerp(50, 60, L.e) * L.is, Rr = L.W * .98, cx = L.W / 2, cy = L.H - L.bot - 74 + Rr;
    return { clock: { x: 40, y: L.top + L.H * .09, w: L.W - 80, h: L.H * .15, a: 'm' }, widgets: [{ t: 'date', x: 40, y: L.top + L.H * .09 + L.H * .155 * Math.max(1, L.clockSize) + 4, w: L.W - 80, h: 20, a: 'm' }],
      deco: [{ t: 'arc', cx, cy, r: Rr }],
      apps: range(n).map(i => { const a = (i - (n - 1) / 2) * .19; return icon(cx + Math.sin(a) * Rr, cy - Math.cos(a) * Rr, s, L.labels ? 12 * L.ts : 0); }) };
  }
  function poster(L) {
    const n = Math.min(L.n, 5), s = lerp(50, 58, L.e) * L.is, y = L.H - L.bot - s / 2 - (L.labels ? 26 : 12), m = 26, g = (L.W - 2 * m - s) / (n - 1);
    return { clock: { x: 14, y: L.top - 6, w: L.W - 28, h: y - s / 2 - L.top - 50, a: 's', fill: 1 }, widgets: [{ t: 'date', x: m, y: y - s / 2 - 40, w: L.W * .55, h: 20, a: 's' }, { t: 'battery', k: 'num', x: L.W - m - 90, y: y - s / 2 - 40, w: 90, h: 20, a: 'e' }],
      apps: range(n).map(i => icon(m + s / 2 + i * g, y, s, L.labels ? 11.5 * L.ts : 0)) };
  }
  function strata(L) {
    const n = Math.min(L.n, 6), flip = L.rand(11, 1) > .5, H = L.H, w = range(n).map(i => 1 + (flip ? n - 1 - i : i) * .16), ch = H * .33, k = (H - ch - L.bot * .9) / w.reduce((a, b) => a + b, 0);
    let y = ch;
    return { clock: { x: 20, y: L.top, w: L.W - 40, h: ch - L.top - 34, a: 's', fill: 1 }, widgets: [{ t: 'date', x: 22, y: ch - 29, w: L.W * .6, h: 20, a: 's' }, { t: 'battery', k: 'num', x: L.W - 112, y: ch - 29, w: 90, h: 20, a: 'e' }],
      apps: w.map((v, i) => { const last = i === n - 1 ? L.bot * .9 : 0, h = v * k + last, f = Math.min((h - last) * .62, 62) * L.ts, yy = y; y += h; return { x: 0, y: yy, w: L.W, h: h + 1, band: 1, plate: [0, 0, L.W, h + 1], glyph: [L.W - 24 - f * .8, (h - last - f * .8) / 2, f * .8], name: { x: 22, y: (h - last) / 2 - f * .6, f, a: 's', w: L.W - 90, big: 1 } }; }) };
  }
  function rail(L) {
    const n = Math.min(L.n, R(lerp(6, 9, L.d))), s = lerp(44, 54, 1 - L.d) * L.is, left = L.rand(11, 2) > .7, x = left ? 22 + s / 2 : L.W - 22 - s / 2, g = Math.min(s + 22, (L.H - L.top - L.bot - 20) / n), y0 = L.H - L.bot - 16 - (n - 1) * g - s / 2;
    const cx = left ? s + 46 : 26, cw = L.W - s - 72, W = [];
    let y = L.H - L.bot - 14; const put = (t, h, k) => { y -= h; W.unshift({ t, k, x: cx, y, w: cw, h }); y -= 18; };
    if (L.d > .5) put('storage', 40, 'bar'); if (L.d > .3) put('battery', 40, 'bar'); if (L.d > .2) put('event', 54);
    return { clock: { x: cx - 4, y: L.top + 4, w: cw, h: L.H * .40, a: 's', fill: 1 }, widgets: [{ t: 'date', x: cx, y: L.top + L.H * .40 + 18, w: cw, h: 20, a: 's' }, ...W], deco: [{ t: 'line', x: left ? s + 32 : L.W - s - 34, y: L.top + 10, h: L.H - L.top - L.bot - 24 }],
      apps: range(n).map(i => icon(x, y0 + i * g, s, 0)) };
  }
  function orbit(L) {
    const cx = L.W / 2, cy = L.top + (L.H - L.top - L.bot) * .43, r = Math.min(L.W * .39, (L.H - L.top - L.bot) * .26), s = lerp(58, 48, L.d) * L.is, n = Math.min(L.n, 8), out = [], phase = L.rand(11, 3) * Math.PI / 4;
    range(n).forEach(i => { const a = i / n * Math.PI * 2 - Math.PI / 2 + phase; out.push(icon(cx + Math.cos(a) * r, cy + Math.sin(a) * r, s, 0)); });
    const m = Math.min(L.n - n, 5), y = L.H - L.bot - s / 2 - 12; if (m > 1) range(m).forEach(i => out.push(icon(34 + s / 2 + i * (L.W - 68 - s) / (m - 1), y, s * .92, 0)));
    const wy = cy + r + s / 2 + (y - s / 2 - (cy + r + s / 2)) / 2 - 24, W = [];
    if (L.d > .4 && y - s / 2 - (cy + r + s / 2) > 62) { W.push({ t: 'event', x: 30, y: wy, w: L.W / 2 - 36, h: 48 }, { t: 'steps', k: 'bar', x: L.W / 2 + 12, y: wy + 4, w: L.W / 2 - 42, h: 40 }); }
    return { clock: { x: cx - r * .62, y: cy - r * .62, w: r * 1.24, h: r * 1.24, a: 'm', mid: 1 }, widgets: [L.clock === 3 ? { t: 'date', x: 30, y: L.top + 2, w: L.W - 60, h: 18, a: 'm' } : { t: 'date', x: cx - r * .6, y: cy + r * .44, w: r * 1.2, h: 18, a: 'm' }, ...W], deco: [{ t: 'orbit', cx, cy, r }, { t: 'orbit', cx, cy, r: r * .66, faint: 1 }, ...(L.d > .3 ? [{ t: 'orbit', cx, cy, r: r * 1.32, faint: 1 }] : [])], apps: out };
  }
  function pebbles(L) {
    const n = Math.min(L.n, R(lerp(8, 14, L.d))), top = L.top + L.H * .24, x0 = 14, x1 = L.W - 14, y1 = L.H - L.bot - 8, area = (x1 - x0) * (y1 - top), w = range(n).map(i => Math.pow(.84, i) + .3), sum = w.reduce((a, b) => a + b * b, 0);
    let k = Math.sqrt(area * .66 / (Math.PI * sum)), out;
    for (let t = 0; t < 40; t++, k *= .965) { // biggest first, each as close to the middle as it fits
      out = []; let ok = true;
      for (let i = 0; i < n && ok; i++) {
        const r = w[i] * k; let best = null, bd = 1e9; const a0 = L.rand(12, i) * 6.28;
        for (let q = 0; q < 900; q++) {
          const a = a0 + q * 2.39996, d = Math.sqrt(q) * 11.5, x = L.W / 2 + Math.cos(a) * d * .8, y = (top + y1) / 2 + Math.sin(a) * d * 1.15;
          if (x - r < x0 || x + r > x1 || y - r < top || y + r > y1) continue;
          if (out.every(o => Math.hypot(o.x - x, o.y - y) >= o.r + r + 5)) { const v = Math.hypot(x - L.W / 2, y - (top + y1) / 2); if (v < bd) { bd = v; best = { x, y, r }; if (q > 200) break; } }
        }
        if (best) out.push(best); else ok = false;
      }
      if (ok) break;
    }
    return { clock: { x: 24, y: L.top + 4, w: L.W - 48, h: L.H * .17, a: 'm' }, widgets: [{ t: 'date', x: 24, y: top - 30, w: L.W - 48, h: 20, a: 'm' }],
      apps: out.map(o => { const s = o.r * 2 * (1 - .24 * (1 - clamp(L.shape.r * 2))), nm = L.labels && s > 74; return icon(o.x, o.y, s, 0, { glyph: nm ? [s * .31, s * .2, s * .38] : [s * .28, s * .28, s * .44], name: nm ? { x: s / 2, y: s * .64, f: clamp(s * .13, 11, 17), a: 'm', w: s * .8, inside: 1 } : null }); }) };
  }
  const BENTO = [
    ['cccc', 'cccc', '01ww', '23ww', '44ee', '56bb', '789s'],
    ['ccww', 'ccww', '0123', 'ee44', 'ee56', '7bbs', '89ts'],
    ['0ccc', '1ccc', '22ww', '34ww', 'eeb5', 'ee67', '89ss'],
    ['wwcc', 'wwcc', '0ee1', '2ee3', '44bb', '5678', 'ss9t'],
  ];
  function bento(L) {
    const T = BENTO[Math.floor(L.rand(11, 4) * BENTO.length) % BENTO.length], m = 16, g = lerp(12, 7, L.d), H = L.H - L.top - L.bot - 8, cw = (L.W - 2 * m - 3 * g) / 4, ch = Math.min((H - 6 * g) / 7, cw * 1.28), y0 = L.top + (H - 7 * ch - 6 * g) * .4, B = {};
    T.forEach((r, j) => [...r].forEach((c, i) => { const b = B[c] || (B[c] = { i, j, i2: i, j2: j }); b.i2 = Math.max(b.i2, i); b.j2 = Math.max(b.j2, j); }));
    const box = b => ({ x: m + b.i * (cw + g), y: y0 + b.j * (ch + g), w: (b.i2 - b.i + 1) * (cw + g) - g, h: (b.j2 - b.j + 1) * (ch + g) - g }), W = [], A = [];
    const kind = { w: ['weather'], e: ['event'], b: ['battery', 'bar'], s: ['storage', 'ring'], t: ['steps', 'ring'] };
    let C; Object.keys(B).sort().forEach(c => { const q = box(B[c]); if (c === 'c') C = q; else if (kind[c]) W.push({ t: kind[c][0], k: kind[c][1], ...q, panel: 1 }); else { const wide = q.w > q.h * 1.4, s = Math.min(q.w, q.h) * .42 * L.is; A.push({ ...q, plate: [0, 0, q.w, q.h], glyph: wide ? [16, q.h / 2 - s / 2, s] : [q.w / 2 - s / 2, q.h / 2 - s / 2 - (L.labels ? 7 : 0), s], name: L.labels ? (wide ? { x: 26 + s, y: q.h / 2 - 10, f: 15 * L.ts, a: 's', w: q.w - s - 30, inside: 1 } : { x: q.w / 2, y: q.h - 21, f: 11 * L.ts, a: 'm', w: q.w, inside: 1 }) : null, tile: 1 }); } });
    const p = 14; return { clock: { x: C.x + p, y: C.y + p, w: C.w - 2 * p, h: C.h - 2 * p - 20, a: 's', fill: 1, panel: C }, widgets: [{ t: 'date', x: C.x + p + 2, y: C.y + C.h - 30, w: C.w - 2 * p, h: 18, a: 's', panelText: 1 }, ...W], apps: A.slice(0, L.n) };
  }
  function hive(L) {
    const across = L.d > .8 ? 5 : 4, hw = (L.W - 20) / across, hh = hw * 1.1547, pitch = hh * .75, top = L.top + L.H * .23, rows = Math.min(across === 5 ? 6 : 5, Math.floor((L.H - L.bot - top - hh * .25) / pitch)), A = [], y0 = top + (L.H - L.bot - top - (rows - 1) * pitch - hh) / 2;
    for (let j = 0; j < rows; j++) { const c = across - j % 2, left = Math.min(c, L.n - A.length), pad = (c - left) * hw / 2; for (let i = 0; i < c && A.length < L.n; i++) { const w = hw * .93, h = hh * .93, x = 10 + pad + (j % 2 ? hw / 2 : 0) + i * hw + (hw - w) / 2, y = y0 + j * pitch + (hh - h) / 2, s = w * .4 * L.is; A.push({ x, y, w, h, hex: 1, plate: [0, 0, w, h], glyph: [w / 2 - s / 2, h / 2 - s / 2 - (L.labels ? 6 : 0), s], name: L.labels ? { x: w / 2, y: h * .64, f: 10.5 * L.ts, a: 'm', w: w * .9, inside: 1 } : null }); } }
    return { clock: { x: 26, y: L.top + 2, w: L.W - 52, h: L.H * .145, a: 's' }, widgets: [{ t: 'date', x: 28, y: top - 32, w: L.W * .5, h: 18, a: 's' }, { t: 'battery', k: 'num', x: L.W - 128, y: top - 32, w: 100, h: 18, a: 'e' }], apps: A };
  }
  function cockpit(L) {
    const m = 16, W = L.W - 2 * m, cols = L.d > .85 ? 5 : 4, pw = W / cols, bar = 38, y9 = L.H - L.bot - bar - 4, y0 = L.top, sh = 42, y1 = y0 + sh + 12, rows = Math.min(cols, 5, Math.ceil(L.n / cols)), lab = L.labels ? 24 : 15, room = y9 - 10 - y1 - 16, s0 = Math.min(pw - 14, 60), sq = clamp(room - rows * (s0 + lab), 110, W * .47), rh = Math.min((room - sq) / rows, s0 + lab + 24), s = Math.min(s0, rh - lab) * L.is, gy = y9 - 10 - rows * rh, rx = m + sq + 12, rw = W - sq - 12, swap = L.rand(11, 5) > .55;
    const lx = swap ? m + rw + 12 : m, rx2 = swap ? m : rx, st = ['net', 'mem', 'temp', 'screen'], ch = sq * .5;
    return { clock: { x: rx2, y: y1 + 2, w: rw, h: ch - 18, a: 's', fill: 1 }, widgets: [...st.map((t, i) => ({ t, k: 'stat', x: m + i * W / 4, y: y0, w: W / 4 - 8, h: sh })), { t: 'radar', x: lx, y: y1, w: sq, h: sq }, { t: 'date', x: rx2, y: y1 + ch - 10, w: rw, h: 16, a: 's' }, { t: 'graph', x: rx2, y: y1 + ch + 14, w: rw, h: sq - ch - 14 }, { t: 'prompt', x: m, y: y9, w: W, h: bar }], deco: [{ t: 'ticks', x: m, y: y0 + sh + 3, w: W }, { t: 'corners', x: 6, y: L.top - 8, w: L.W - 12, h: L.H - L.top - L.bot + 12 }],
      apps: range(Math.min(L.n, rows * cols)).map(i => icon(m + pw * (i % cols + .5), gy + Math.floor(i / cols) * rh + s / 2 + 4, s, L.labels ? 10 * L.ts : 0)) };
  }
  function terminal(L) {
    const m = 20, W = L.W - 2 * m, bar = 34, y9 = L.H - L.bot - bar, ch = L.H * .115, y1 = L.top + ch + 12, sh = 74, y2 = y1 + 20 + sh + 12, f = 14.5 * L.ts, n = Math.min(L.n, Math.floor((y9 - y2 - 6) / (f * 1.85))), rh = Math.min((y9 - y2 - 6) / n, f * 2.4);
    return { clock: { x: m, y: L.top, w: W, h: ch, a: 's' }, widgets: [{ t: 'date', x: m, y: y1 - 4, w: W, h: 18, a: 's' }, { t: 'text', x: m, y: y1 + 20, w: W, h: sh }, { t: 'prompt', x: m, y: y9, w: W, h: bar }],
      apps: range(n).map(i => ({ x: m, y: y2 + i * rh, w: W, h: rh, plate: null, glyph: [0, rh / 2 - f * .58, f * 1.16], name: { x: f * 1.9, y: rh / 2 - f * .62, f, a: 's', w: W * .5 }, meta: { x: W, y: rh / 2 - f * .55, f: f * .84, a: 'e' } })) };
  }
  const range = n => Array.from({ length: Math.max(0, n) }, (_, i) => i);
  const F = [whisper, horizon, poster, strata, rail, orbit, pebbles, bento, hive, cockpit, terminal];
  function arrange(look, W, H, n, top, bot) {
    const L = Object.assign({}, look, { W, H, n, top, bot, is: look.iconSize, ts: look.textSize }), o = F[look.layout](L);
    o.deco = o.deco || []; return o;
  }
  return { arrange };
})();
if (typeof module !== 'undefined') module.exports = Layouts;
