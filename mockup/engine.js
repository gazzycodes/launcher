// The style engine: three dials + a seed + a few pins -> a complete look.
// Pure functions, no DOM. The Android app's Kotlin engine is a port of this file, and golden tests compare the two.
// Order in every list below is part of the share-code format: only ever append.
const Engine = (() => {
  const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x));
  const lerp = (a, b, t) => a + (b - a) * t;

  // Stable noise for (seed, salt, index): 0..1
  function noise(seed, salt, i) {
    let a = (Math.imul(seed + 1, 0x9E3779B1) ^ Math.imul(salt + 7, 0x85EBCA6B) ^ Math.imul(i + 13, 0xC2B2AE35)) | 0;
    a = Math.imul(a ^ (a >>> 15), 0x2C1B3C6D); a = Math.imul(a ^ (a >>> 12), 0x297A2D39);
    return ((a ^ (a >>> 15)) >>> 0) / 4294967296;
  }

  // name, centre on the dials (minimal>geek, calm>loud, soft>sharp)
  const LAYOUTS = [
    ['Whisper', .04, .18, .55], ['Horizon', .12, .30, .12], ['Poster', .22, .80, .72], ['Strata', .34, .97, .93],
    ['Rail', .36, .36, .86], ['Orbit', .55, .45, .15], ['Pebbles', .42, .92, .06], ['Bento', .62, .66, .45],
    ['Hive', .76, .55, .84], ['Cockpit', .92, .70, .68], ['Terminal', .95, .18, .97],
  ];
  const WALLS = [
    ['Plain', .05, .05, .5], ['Sun', .15, .55, .1], ['Hills', .25, .35, .1], ['Contours', .75, .35, .3],
    ['Rings', .5, .6, .35], ['Halftone', .45, .85, .55], ['Grid', .92, .3, .9], ['Facets', .55, .75, .95],
    ['Beams', .3, .9, .85], ['Blobs', .3, .75, .02], ['Columns', .7, .8, .75],
    ['Phone', 9, 9, 9], ['Photo', 9, 9, 9], // centres out of reach: only ever picked by hand
  ];
  // display family, weight, text family, weight, centre, width factor for big numerals
  const FONTS = [
    ['Hanken Grotesk', 300, 'Hanken Grotesk', 500, .10, .20, .45],
    ['Instrument Serif', 400, 'Instrument Sans', 500, .08, .30, .35],
    ['Nunito', 800, 'Nunito', 700, .35, .55, .05],
    ['Fredoka', 600, 'Fredoka', 500, .40, .90, .02],
    ['Unbounded', 700, 'Unbounded', 400, .40, .85, .30],
    ['Anton', 400, 'Archivo', 600, .25, .95, .80],
    ['Syne', 800, 'Syne', 600, .35, .75, .60],
    ['Space Grotesk', 500, 'Space Grotesk', 500, .60, .50, .55],
    ['Chakra Petch', 600, 'Chakra Petch', 500, .75, .65, .90],
    ['Oxanium', 600, 'Oxanium', 500, .85, .55, .70],
    ['JetBrains Mono', 500, 'JetBrains Mono', 500, .95, .20, .85],
    ['Doto', 900, 'Space Mono', 400, .90, .40, .45],
    ['Big Shoulders Display', 800, 'Big Shoulders Text', 600, .50, .80, .98],
    ['Quicksand', 500, 'Quicksand', 600, .15, .25, .03],
  ];
  const CLOCKS = ['Line', 'Stacked', 'Words', 'Ring', 'Segments', 'Dots', 'Bars'];
  const ICONS = [
    ['Bare', .10, .15, .60], ['Line', .55, .18, .80], ['Tint', .40, .30, .15], ['Invert', .35, .62, .75],
    ['Accent', .45, .82, .45], ['Spectrum', .60, .98, .20], ['Glass', .85, .55, .50],
    ['Original', 9, 9, 9],
  ];
  // name, bg, ink, accent, second, centre
  const PALETTES = [
    ['Void', '#000000', '#f2f2f2', '#ffffff', '#7a7a7a', .30, .05, .60],
    ['Bone', '#efefea', '#121212', '#ff3b1d', '#8d8c86', .15, .25, .60],
    ['Moss', '#17241c', '#e2ebd8', '#c4ee6b', '#6f9474', .40, .35, .25],
    ['Clay', '#c4533a', '#fff3e6', '#ffd9a8', '#6d2114', .25, .70, .30],
    ['Cobalt', '#1537f5', '#ffffff', '#ffe34d', '#8fa3ff', .40, .90, .60],
    ['Signal', '#ff4a1c', '#1a0600', '#fff4ec', '#8f1d00', .35, .98, .75],
    ['Fog', '#c9d3d6', '#17262c', '#1f5f7a', '#6d8791', .15, .12, .30],
    ['Lilac', '#d6c8ff', '#1c1042', '#5a2bff', '#d6418f', .30, .65, .10],
    ['Acid', '#d4fb2c', '#0f1400', '#6a00e0', '#4c6a00', .55, .97, .65],
    ['Plum', '#280e2d', '#ffe3f6', '#ff62aa', '#9a6cff', .50, .70, .15],
    ['Abyss', '#041a29', '#d9f4ff', '#38e1ff', '#2b86ad', .70, .45, .35],
    ['Reactor', '#090c0a', '#d6ffe5', '#3cff8c', '#ffb224', .97, .55, .75],
    ['Blueprint', '#0d3a86', '#e9f2ff', '#a5d3ff', '#6d9be6', .85, .30, .90],
    ['Dune', '#e3cda8', '#35200d', '#b83a0a', '#0c6a62', .20, .40, .25],
    ['Rose', '#ffcfd4', '#470b1a', '#d9153f', '#f0774c', .25, .60, .05],
    ['Mint', '#aeeccf', '#05261b', '#00704f', '#e4502f', .35, .55, .10],
    ['Graphite', '#18191c', '#e9e9ec', '#ff7d1f', '#7b8190', .75, .40, .70],
    ['Ultraviolet', '#11002b', '#efe5ff', '#b592ff', '#00e6c0', .85, .80, .50],
    ['Poppy', '#ffffff', '#d4150f', '#d4150f', '#141414', .15, .80, .90],
    ['Oxblood', '#360a11', '#ffe9dc', '#ff9b75', '#c23a4c', .30, .45, .55],
    ['Ice', '#e6f4ff', '#05233a', '#0070e0', '#e83f92', .45, .35, .40],
    ['Brass', '#12100a', '#f1e2b4', '#e8b725', '#8b7740', .60, .25, .85],
    ['Tide', '#00695f', '#eafff8', '#ffb59a', '#7fd6c4', .30, .75, .15],
    ['Slate', '#2b3440', '#eef3f8', '#8fd0ff', '#8796a8', .45, .15, .55],
  ];

  // ---- colour -------------------------------------------------------------
  const hex2rgb = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16) / 255);
  const rgb2hex = c => '#' + c.map(v => Math.round(clamp(v) * 255).toString(16).padStart(2, '0')).join('');
  const lin = v => v <= .04045 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4);
  const unlin = v => v <= .0031308 ? v * 12.92 : 1.055 * Math.pow(v, 1 / 2.4) - .055;
  function toLch(h) {
    const [r, g, b] = hex2rgb(h).map(lin);
    const l = Math.cbrt(.4122214708 * r + .5363325363 * g + .0514459929 * b);
    const m = Math.cbrt(.2119034982 * r + .6806995451 * g + .1073969566 * b);
    const s = Math.cbrt(.0883024619 * r + .2817188376 * g + .6299787005 * b);
    const L = .2104542553 * l + .793617785 * m - .0040720468 * s;
    const A = 1.9779984951 * l - 2.428592205 * m + .4505937099 * s;
    const B = .0259040371 * l + .7827717662 * m - .808675766 * s;
    return [L, Math.hypot(A, B), Math.atan2(B, A)];
  }
  function lchRgb([L, C, H]) {
    const A = C * Math.cos(H), B = C * Math.sin(H);
    const l = (L + .3963377774 * A + .2158037573 * B) ** 3, m = (L - .1055613458 * A - .0638541728 * B) ** 3, s = (L - .0894841775 * A - 1.291485548 * B) ** 3;
    return [4.0767416621 * l - 3.3077115913 * m + .2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - .3413193965 * s, -.0041960863 * l - .7034186147 * m + 1.707614701 * s];
  }
  function fromLch(c) { // pull chroma in until the colour exists on a screen
    let [L, C, H] = c;
    for (let i = 0; i < 24; i++) { const r = lchRgb([L, C, H]); if (r.every(v => v >= -.0005 && v <= 1.0005)) return rgb2hex(r.map(v => unlin(clamp(v)))); C *= .9; }
    return rgb2hex(lchRgb([L, 0, H]).map(v => unlin(clamp(v))));
  }
  const lum = h => { const [r, g, b] = hex2rgb(h).map(lin); return .2126 * r + .7152 * g + .0722 * b; };
  const contrast = (a, b) => { const x = lum(a), y = lum(b); return (Math.max(x, y) + .05) / (Math.min(x, y) + .05); };
  const mix = (a, b, t) => { const x = hex2rgb(a), y = hex2rgb(b); return rgb2hex(x.map((v, i) => lerp(v, y[i], t))); };
  const on = (bg, a, b) => contrast(bg, a) >= contrast(bg, b) ? a : b; // the more readable of two colours
  // the furthest mix of two colours that text in `ink` can still be read on
  function safeMix(bg, to, t, ink, min) { for (let i = 0; i < 12; i++) { const c = mix(bg, to, t); if (contrast(c, ink) >= min) return c; t *= .8; } return bg; }

  // ---- picking ------------------------------------------------------------
  function pick(list, at, dials, seed, salt, loose, taste) {
    let best = 0, score = -1e9;
    list.forEach((it, i) => {
      const dx = it[at] - dials[0], dy = it[at + 1] - dials[1], dz = it[at + 2] - dials[2];
      const v = -Math.sqrt(dx * dx * 1.2 + dy * dy + dz * dz * .9) + noise(seed, salt, i) * loose + ((taste && taste[i]) || 0);
      if (v > score) { score = v; best = i; }
    });
    return best;
  }

  // Icon outline: corner size as a share of the box, and how round (1) or cut (0) the corner is.
  // The same eight-segment outline makes circle, squircle, square, cut corner and hexagon, so any one can morph into any other.
  function shape(s) {
    const K = [[0, .5, .5523, 1], [.22, .5, .74, 1], [.45, .32, .62, 1], [.68, .14, .5523, 1], [.8, .03, .5523, 1], [.86, .03, .5523, 0], [1, .24, .5523, 0]];
    let i = 0; while (i < K.length - 2 && s > K[i + 1][0]) i++;
    const a = K[i], b = K[i + 1], t = clamp((s - a[0]) / (b[0] - a[0]));
    return { r: lerp(a[1], b[1], t), c: lerp(a[2], b[2], t), round: lerp(a[3], b[3], t) };
  }
  function outline(x, y, w, h, sh, hexed) {
    const m = Math.min(w, h), rx = hexed ? w / 2 : Math.min(w / 2, sh.r * m), ry = hexed ? h / 4 : Math.min(h / 2, sh.r * m);
    const rd = hexed ? 0 : sh.round, c = sh.c, p = [];
    const f = v => Math.round(v * 100) / 100, P = (a, b) => f(a) + ' ' + f(b);
    const corner = (x0, y0, x1, y1, cx, cy) => { // from (x0,y0) to (x1,y1) around corner (cx,cy)
      const a = [lerp(x0, cx, c), lerp(y0, cy, c)], b = [lerp(x1, cx, c), lerp(y1, cy, c)];
      const a2 = [lerp(x0, x1, 1 / 3), lerp(y0, y1, 1 / 3)], b2 = [lerp(x0, x1, 2 / 3), lerp(y0, y1, 2 / 3)];
      p.push('C' + P(lerp(a2[0], a[0], rd), lerp(a2[1], a[1], rd)) + ' ' + P(lerp(b2[0], b[0], rd), lerp(b2[1], b[1], rd)) + ' ' + P(x1, y1));
    };
    p.push('M' + P(x + rx, y), 'L' + P(x + w - rx, y)); corner(x + w - rx, y, x + w, y + ry, x + w, y);
    p.push('L' + P(x + w, y + h - ry)); corner(x + w, y + h - ry, x + w - rx, y + h, x + w, y + h);
    p.push('L' + P(x + rx, y + h)); corner(x + rx, y + h, x, y + h - ry, x, y + h);
    p.push('L' + P(x, y + ry)); corner(x, y + ry, x + rx, y, x, y); p.push('Z');
    return p.join('');
  }

  const LAYOUT_CLOCK = [0, 0, 1, 1, 1, 3, 0, 1, 0, 4, 5];

  // look = {d,e,s: 0..127, seed: 0..65535, pins:{layout,palette,font,clock,wall,icon,clockSize,iconSize,textSize,labels}}
  function derive(look, taste) {
    const { d: D, e: E, s: S, seed } = look, p = look.pins || {}, dials = [D / 127, E / 127, S / 127], [d, e, s] = dials, t = taste || {};
    const get = (k, f) => p[k] == null ? f() : p[k];
    const layout = get('layout', () => pick(LAYOUTS, 1, dials, seed, 1, .16, t.layout));
    const pi = get('palette', () => pick(PALETTES, 5, dials, seed, 2, .62, t.palette));
    const font = get('font', () => pick(FONTS, 4, dials, seed, 3, .34, t.font));
    const wall = get('wall', () => pick(WALLS, 1, dials, seed, 4, .42, t.wall));
    const icon = get('icon', () => pick(ICONS, 1, dials, seed, 5, .30, t.icon));
    let clock = p.clock;
    if (clock == null) { clock = LAYOUT_CLOCK[layout]; const n = noise(seed, 6, layout); if (n > .72) clock = [2, 3, 1, 6, 0, 3, 2, 0, 6, 5, 4][layout]; }

    // palette: turn the hue a little so two phones on one palette still differ, and let calm/loud set the strength
    const P = PALETTES[pi], turn = p.palette == null ? (noise(seed, 7, 0) - .5) * .42 : 0, boost = lerp(.62, 1.18, e);
    const tune = (h, k) => { const c = toLch(h); return fromLch([c[0], c[1] * (c[1] > .02 ? lerp(1, boost, k) : 1), c[2] + turn]); };
    const bg = tune(P[1], .7); let ink = tune(P[2], .3), accent = tune(P[3], 1), second = tune(P[4], 1);
    if (contrast(ink, bg) < 5.5) ink = on(bg, '#ffffff', '#0b0b0b');
    for (let i = 0; i < 10 && contrast(accent, bg) < 2.6; i++) accent = mix(accent, ink, .18);
    for (let i = 0; i < 10 && contrast(second, bg) < 1.8; i++) second = mix(second, ink, .15);
    const dark = lum(bg) < .2;
    let muted = mix(ink, bg, .38); for (let i = 0; i < 8 && contrast(muted, bg) < 4.5; i++) muted = mix(muted, ink, .25);
    const surface = safeMix(bg, ink, .1, ink, 5), wash = safeMix(bg, accent, lerp(.07, .3, e), ink, 4.5);
    const spectrum = [accent, second, mix(accent, second, .5), ink, mix(accent, bg, .35), mix(second, ink, .45)].map(c => contrast(c, bg) < 1.35 ? mix(c, ink, .3) : c);
    return {
      d, e, s, seed, layout, palette: pi, font, wall, icon, clock,
      bg, ink, accent, second, muted, surface, wash, spectrum, dark, onAccent: on(accent, bg, ink),
      shape: shape(s), stroke: lerp(1.5, 2.3, e) * lerp(1, .85, d), roundCaps: s < .62,
      clockSize: get('clockSize', () => 32) / 32, iconSize: get('iconSize', () => 32) / 32, textSize: get('textSize', () => 32) / 32,
      labels: get('labels', () => d > .28 && d < .9 ? 1 : 0), hexed: layout === 8,
      living: clamp((d - .5) * 2.4), ms: Math.round(lerp(520, 300, s) * lerp(1.15, .9, e)), bounce: (1 - s) * lerp(.1, .5, e),
      rand: (salt, i) => noise(seed, salt, i),
    };
  }

  // ---- share codes ----------------------------------------------------------
  // version(3) d(7) e(7) s(7) seed(16) = 40 bits = 8 letters, then 10 bits a pin: key(4) value(6)
  const ABC = '0123456789ABCDEFGHJKMNPQRSTVWXYZ';
  const PINS = ['layout', 'palette', 'font', 'clock', 'wall', 'icon', 'clockSize', 'iconSize', 'textSize', 'labels'];
  function encode(k) {
    let bits = ''; const put = (v, n) => bits += v.toString(2).padStart(n, '0');
    put(1, 3); put(k.d, 7); put(k.e, 7); put(k.s, 7); put(k.seed, 16);
    PINS.forEach((n, i) => { if (k.pins && k.pins[n] != null) { put(i, 4); put(k.pins[n], 6); } });
    return bits.match(/.{5}/g).map(b => ABC[parseInt(b, 2)]).join('').replace(/(.{4})(?=.)/g, '$1-');
  }
  function decode(text) {
    const s = String(text).toUpperCase().replace(/O/g, '0').replace(/[IL]/g, '1').replace(/[^0-9A-Z]/g, '');
    if (s.length < 8 || s.length % 2) return null;
    let bits = ''; for (const c of s) { const i = ABC.indexOf(c); if (i < 0) return null; bits += i.toString(2).padStart(5, '0'); }
    let at = 0; const get = n => { const v = parseInt(bits.slice(at, at + n), 2); at += n; return v; };
    if (get(3) !== 1) return null;
    const k = { d: get(7), e: get(7), s: get(7), seed: get(16), pins: {} };
    const max = { layout: LAYOUTS.length, palette: PALETTES.length, font: FONTS.length, clock: CLOCKS.length, wall: WALLS.length, icon: ICONS.length, labels: 2 };
    while (at + 10 <= bits.length) { const n = PINS[get(4)], v = get(6); if (!n || (max[n] && v >= max[n])) return null; k.pins[n] = v; }
    return k;
  }
  return { clamp, lerp, noise, LAYOUTS, WALLS, FONTS, CLOCKS, ICONS, PALETTES, PINS, derive, shape, outline, encode, decode, mix, on, contrast, lum, safeMix, toLch, fromLch };
})();
if (typeof module !== 'undefined') module.exports = Engine;
