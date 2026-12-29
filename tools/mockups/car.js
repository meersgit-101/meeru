/*
 * Meeru studio car SVG generator — used by the static mockup pages and to export
 * standalone car SVGs for the landing page. Works in the browser (window.MeeruCars)
 * and in Node (module.exports).
 */
(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.MeeruCars = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  function clamp(v, a, b) { return Math.max(a, Math.min(b, v)); }
  function hexToRgb(hex) {
    let h = String(hex).replace('#', '');
    if (h.length === 3) h = h[0] + h[0] + h[1] + h[1] + h[2] + h[2];
    return [parseInt(h.slice(0, 2), 16), parseInt(h.slice(2, 4), 16), parseInt(h.slice(4, 6), 16)];
  }
  function rgbToHex(r, g, b) {
    const c = (v) => clamp(Math.round(v), 0, 255).toString(16).padStart(2, '0');
    return '#' + c(r) + c(g) + c(b);
  }
  /** amt > 0 lightens toward white, amt < 0 darkens toward black. */
  function shade(hex, amt) {
    const [r, g, b] = hexToRgb(hex);
    if (amt >= 0) return rgbToHex(r + (255 - r) * amt, g + (255 - g) * amt, b + (255 - b) * amt);
    return rgbToHex(r * (1 + amt), g * (1 + amt), b * (1 + amt));
  }
  function lum(hex) {
    const [r, g, b] = hexToRgb(hex);
    return (0.299 * r + 0.587 * g + 0.114 * b) / 255;
  }

  const PLATES = {
    punjab: { bg: '#0B6B3A', fg: '#FFFFFF', band: '#0A5C32', label: 'PUNJAB' },
    islamabad: { bg: '#14488C', fg: '#FFFFFF', band: '#103C78', label: 'ISLAMABAD' },
    sindh: { bg: '#F2C200', fg: '#111111', band: '#DDB000', label: 'SINDH' },
    kpk: { bg: '#3A3F47', fg: '#FFFFFF', band: '#2E3238', label: 'KPK' }
  };

  // Side-profile silhouettes. Front of the car is on the RIGHT.
  const KINDS = {
    hatch: {
      body: 'M 792 322 C 814 320 824 306 822 284 C 818 248 798 226 760 216 C 702 204 652 196 628 176 C 598 130 566 112 512 110 L 300 112 C 236 118 196 150 166 204 C 126 208 96 226 90 256 C 84 288 96 316 118 322 Z',
      glass: 'M 222 202 C 246 160 276 134 312 128 L 462 126 C 500 128 530 142 558 172 L 576 200 Z',
      pillars: ['M 388 127 L 406 127 L 410 201 L 390 202 Z'],
      seams: ['M 398 204 L 398 320', 'M 566 205 C 574 240 574 286 568 320'],
      handles: [[326, 232], [486, 234]],
      head: 'M 742 220 L 800 228 L 814 244 L 770 242 Z',
      tail: 'M 88 252 L 140 240 L 142 258 L 92 270 Z',
      mirror: [586, 186],
      plate: [138, 222, 108, 28],
      roofY: 110, bottomY: 322, beltY: 202,
      wheelR: 62, wheelY: 330, frontX: 664, rearX: 236, skirt: [306, 326]
    },
    sedan: {
      body: 'M 792 320 C 814 318 824 304 824 284 C 824 250 808 228 774 220 C 716 208 640 202 604 186 C 566 152 522 126 468 122 L 346 124 C 282 132 244 168 214 218 L 132 226 C 100 232 78 240 70 262 C 62 286 68 314 84 320 Z',
      glass: 'M 232 210 C 258 172 290 142 350 134 L 458 132 C 500 136 536 156 570 186 L 584 210 Z',
      pillars: ['M 392 133 L 410 133 L 414 210 L 394 210 Z'],
      seams: ['M 404 212 L 404 318', 'M 572 212 C 580 244 580 284 574 318', 'M 224 214 C 226 250 232 290 240 318'],
      handles: [[330, 238], [486, 240]],
      head: 'M 744 224 L 802 230 L 814 246 L 772 244 Z',
      tail: 'M 66 262 L 124 246 L 128 262 L 72 278 Z',
      mirror: [594, 192],
      plate: [134, 222, 108, 28],
      roofY: 122, bottomY: 320, beltY: 210,
      wheelR: 62, wheelY: 330, frontX: 664, rearX: 236, skirt: [312, 252]
    },
    liftback: {
      body: 'M 790 320 C 812 318 824 304 824 284 C 824 250 808 228 774 220 C 716 208 642 202 606 186 C 566 150 520 124 462 120 C 410 118 360 122 322 138 C 268 170 220 214 138 236 C 104 244 78 252 70 270 C 62 292 70 314 86 320 Z',
      glass: 'M 212 212 C 262 180 312 152 372 138 L 458 130 C 500 134 536 154 570 186 L 584 212 Z',
      pillars: ['M 414 131 L 432 131 L 438 212 L 416 212 Z'],
      seams: ['M 428 214 L 428 318', 'M 566 212 C 574 242 574 282 568 318', 'M 214 216 C 218 250 224 288 232 318'],
      handles: [[350, 240], [496, 242]],
      head: 'M 744 224 L 802 230 L 814 246 L 772 244 Z',
      tail: 'M 64 274 L 120 258 L 124 274 L 70 290 Z',
      mirror: [596, 192],
      plate: [140, 222, 108, 28],
      roofY: 120, bottomY: 320, beltY: 212,
      wheelR: 62, wheelY: 330, frontX: 664, rearX: 236, skirt: [312, 252]
    },
    suv: {
      body: 'M 794 316 C 816 314 828 302 828 282 C 828 244 812 220 778 212 C 716 198 642 190 604 176 C 566 128 524 98 470 94 L 300 94 C 210 96 160 104 128 128 C 92 160 82 214 76 252 C 70 284 78 310 96 316 Z',
      glass: 'M 150 200 C 172 164 196 132 232 116 L 286 108 L 466 108 C 506 112 540 136 572 178 L 586 200 Z',
      pillars: ['M 388 107 L 406 107 L 412 201 L 390 201 Z', 'M 262 108 L 280 108 L 284 200 L 264 200 Z'],
      seams: ['M 400 202 L 400 314', 'M 572 204 C 580 240 580 280 574 314', 'M 146 204 C 150 246 156 284 164 314'],
      handles: [[330, 230], [484, 232]],
      head: 'M 744 216 L 804 224 L 818 242 L 772 240 Z',
      tail: 'M 74 236 L 120 228 L 124 262 L 80 272 Z',
      mirror: [598, 186],
      plate: [136, 208, 106, 28],
      roofY: 94, bottomY: 316, beltY: 200,
      wheelR: 68, wheelY: 324, frontX: 664, rearX: 232, skirt: [302, 306]
    },
    crossover: {
      body: 'M 792 320 C 814 318 824 304 824 284 C 824 246 808 222 776 214 C 718 202 644 194 606 178 C 568 136 528 108 476 104 L 330 104 C 260 106 200 114 156 138 C 108 168 86 214 78 252 C 72 286 78 312 96 320 Z',
      glass: 'M 164 204 C 186 168 212 142 248 126 L 330 116 L 470 116 C 508 120 540 140 572 178 L 586 204 Z',
      pillars: ['M 384 115 L 402 115 L 408 204 L 386 204 Z', 'M 268 117 L 286 117 L 290 203 L 270 203 Z'],
      seams: ['M 396 206 L 396 318', 'M 570 206 C 578 240 578 280 572 318', 'M 170 206 C 174 246 180 284 188 318'],
      handles: [[326, 234], [480, 236]],
      head: 'M 744 218 L 802 226 L 816 243 L 772 241 Z',
      tail: 'M 78 244 L 124 234 L 128 262 L 82 274 Z',
      mirror: [598, 188],
      plate: [140, 214, 106, 28],
      roofY: 104, bottomY: 320, beltY: 204,
      wheelR: 65, wheelY: 327, frontX: 666, rearX: 234, skirt: [306, 312]
    },
    pickup: {
      body: 'M 794 316 C 816 314 826 302 826 282 C 826 246 810 222 776 214 C 714 202 642 192 604 178 C 566 136 524 110 470 106 L 372 108 C 320 124 296 170 286 212 L 80 212 L 72 264 C 66 288 70 310 84 316 Z',
      glass: 'M 322 212 C 334 172 356 138 396 122 L 468 120 C 506 124 538 146 572 184 L 586 212 Z',
      pillars: ['M 440 119 L 456 119 L 460 212 L 442 212 Z'],
      seams: ['M 448 214 L 448 314', 'M 572 214 C 580 246 580 282 574 314', 'M 294 216 L 294 314'],
      handles: [[492, 238]],
      head: 'M 744 218 L 802 226 L 816 243 L 772 241 Z',
      tail: 'M 70 216 L 86 214 L 88 252 L 72 254 Z',
      mirror: [598, 190],
      plate: [106, 216, 106, 28],
      roofY: 106, bottomY: 316, beltY: 212,
      wheelR: 66, wheelY: 325, frontX: 664, rearX: 232, skirt: [302, 306],
      bed: [84, 216, 286, 212]
    },
    van: {
      body: 'M 794 318 C 816 316 828 302 828 284 C 828 248 814 224 780 214 C 728 198 672 186 644 172 C 624 130 600 102 560 98 L 150 98 C 104 100 78 118 74 150 L 68 250 C 66 290 76 314 96 318 Z',
      glass: 'M 132 210 C 150 172 168 136 204 114 L 230 110 L 548 110 C 578 116 600 140 622 176 L 636 210 Z',
      pillars: ['M 372 109 L 390 109 L 396 211 L 374 211 Z', 'M 236 110 L 254 110 L 258 211 L 238 211 Z'],
      seams: ['M 384 212 L 384 316', 'M 626 212 C 634 244 634 282 628 316', 'M 148 212 L 148 316'],
      handles: [[316, 236], [480, 236]],
      head: 'M 744 220 L 802 228 L 816 244 L 772 242 Z',
      tail: 'M 64 232 L 82 224 L 86 264 L 68 272 Z',
      mirror: [644, 186],
      plate: [140, 222, 106, 28],
      roofY: 98, bottomY: 318, beltY: 210,
      wheelR: 60, wheelY: 332, frontX: 662, rearX: 238, skirt: [306, 326]
    }
  };

  let uidCounter = 0;

  /**
   * Build the SVG markup for a studio car.
   * opts: { kind, paint, rim: 'sport'|'mesh'|'steel', plate, province, accent, accentGlow,
   *         lights: boolean, plateShow: boolean, id: string }
   */
  function svg(opts) {
    opts = opts || {};
    const kindKey = KINDS[opts.kind] ? opts.kind : 'sedan';
    const K = KINDS[kindKey];
    const paint = opts.paint || '#D61F2C';
    const accent = opts.accent || '#FF3B4E';
    const glow = opts.accentGlow || '#FF7A88';
    const rim = opts.rim || 'sport';
    const uid = opts.id || ('mc' + (++uidCounter));
    const plate = PLATES[opts.province] || PLATES.punjab;
    const plateText = opts.plate || 'LEB-1234';
    const lights = opts.lights !== false;
    const plateShow = opts.plateShow !== false;

    const dark = lum(paint) < 0.22;
    const hi = shade(paint, dark ? 0.42 : 0.55);
    const mid = paint;
    const lo = shade(paint, -0.55);
    const edge = shade(paint, dark ? 0.55 : 0.75);

    const R = K.wheelR;
    const WY = K.wheelY;
    const wellR = R + 12;

    // ---- defs ----
    const defs = [];
    defs.push(`<linearGradient id="${uid}-paint" x1="0" y1="${K.roofY}" x2="0" y2="${K.bottomY + 10}" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="${shade(paint, dark ? 0.28 : 0.42)}"/>
      <stop offset="0.32" stop-color="${hi}"/>
      <stop offset="0.52" stop-color="${mid}"/>
      <stop offset="0.82" stop-color="${shade(paint, -0.3)}"/>
      <stop offset="1" stop-color="${lo}"/>
    </linearGradient>`);
    defs.push(`<linearGradient id="${uid}-sheen" x1="0" y1="${K.roofY}" x2="0" y2="${K.beltY + 40}" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="#ffffff" stop-opacity="0.42"/>
      <stop offset="0.55" stop-color="#ffffff" stop-opacity="0.06"/>
      <stop offset="1" stop-color="#ffffff" stop-opacity="0"/>
    </linearGradient>`);
    defs.push(`<linearGradient id="${uid}-glass" x1="0" y1="${K.roofY + 6}" x2="0" y2="${K.beltY}" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="#2A3D57"/>
      <stop offset="0.45" stop-color="#121D2E"/>
      <stop offset="1" stop-color="#070C14"/>
    </linearGradient>`);
    defs.push(`<linearGradient id="${uid}-streak" x1="0" y1="0" x2="1" y2="0">
      <stop offset="0" stop-color="#ffffff" stop-opacity="0"/>
      <stop offset="0.5" stop-color="#ffffff" stop-opacity="0.55"/>
      <stop offset="1" stop-color="#ffffff" stop-opacity="0"/>
    </linearGradient>`);
    defs.push(`<linearGradient id="${uid}-rim" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0" stop-color="${rim === 'steel' ? '#3A4048' : '#E8EDF3'}"/>
      <stop offset="0.5" stop-color="${rim === 'steel' ? '#171B20' : '#9AA6B5'}"/>
      <stop offset="1" stop-color="${rim === 'steel' ? '#0C0F13' : '#5C6877'}"/>
    </linearGradient>`);
    defs.push(`<radialGradient id="${uid}-tyre" cx="0.5" cy="0.45" r="0.6">
      <stop offset="0" stop-color="#1B2028"/>
      <stop offset="0.72" stop-color="#0C0F14"/>
      <stop offset="1" stop-color="#05070A"/>
    </radialGradient>`);
    defs.push(`<linearGradient id="${uid}-hl" x1="0" y1="0" x2="1" y2="0">
      <stop offset="0" stop-color="#FFF6DD"/>
      <stop offset="0.6" stop-color="#EAF6FF"/>
      <stop offset="1" stop-color="#8FD8FF"/>
    </linearGradient>`);
    defs.push(`<linearGradient id="${uid}-tl" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0" stop-color="#FF5A66"/>
      <stop offset="1" stop-color="#8E0A16"/>
    </linearGradient>`);
    defs.push(`<radialGradient id="${uid}-shadow" cx="0.5" cy="0.5" r="0.5">
      <stop offset="0" stop-color="#000000" stop-opacity="0.72"/>
      <stop offset="0.6" stop-color="#000000" stop-opacity="0.4"/>
      <stop offset="1" stop-color="#000000" stop-opacity="0"/>
    </radialGradient>`);
    defs.push(`<radialGradient id="${uid}-glow" cx="0.5" cy="0.5" r="0.5">
      <stop offset="0" stop-color="${glow}" stop-opacity="0.55"/>
      <stop offset="0.55" stop-color="${accent}" stop-opacity="0.18"/>
      <stop offset="1" stop-color="${accent}" stop-opacity="0"/>
    </radialGradient>`);
    defs.push(`<radialGradient id="${uid}-lamp" cx="0.5" cy="0.5" r="0.5">
      <stop offset="0" stop-color="#FFFFFF" stop-opacity="0.9"/>
      <stop offset="0.4" stop-color="#BFE8FF" stop-opacity="0.45"/>
      <stop offset="1" stop-color="#BFE8FF" stop-opacity="0"/>
    </radialGradient>`);
    defs.push(`<linearGradient id="${uid}-reflFade" x1="0" y1="392" x2="0" y2="520" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="#ffffff" stop-opacity="0.55"/>
      <stop offset="0.45" stop-color="#ffffff" stop-opacity="0.18"/>
      <stop offset="1" stop-color="#ffffff" stop-opacity="0"/>
    </linearGradient>`);
    defs.push(`<mask id="${uid}-reflMask" maskUnits="userSpaceOnUse" x="0" y="392" width="900" height="128">
      <rect x="0" y="392" width="900" height="128" fill="url(#${uid}-reflFade)"/>
    </mask>`);
    defs.push(`<clipPath id="${uid}-bodyClip"><path d="${K.body}"/></clipPath>`);
    defs.push(`<clipPath id="${uid}-glassClip"><path d="${K.glass}"/></clipPath>`);

    // ---- wheels ----
    function wheel(cx) {
      const r0 = R * 0.24;
      const r1 = R * 0.62;
      let spokes = '';
      if (rim === 'mesh') {
        for (let i = 0; i < 10; i++) {
          const a = i * 36;
          spokes += `<rect x="${-2.1}" y="${-r1 + 4}" width="4.2" height="${r1 - r0 - 3}" rx="2" fill="#D7DEE7" transform="rotate(${a})"/>`;
        }
      } else if (rim === 'steel') {
        spokes = `<circle r="${r1 * 0.42}" fill="url(#${uid}-rim)" stroke="#B9C3CF" stroke-opacity="0.45" stroke-width="2"/>
          <circle r="5" fill="#8A95A3"/>`;
      } else {
        for (let i = 0; i < 5; i++) {
          const a = i * 72;
          spokes += `<g transform="rotate(${a})">
            <path d="M -8 ${-r0} L -11 ${-r1 + 6} L -3 ${-r1 + 2} L -2 ${-r0} Z" fill="#DDE4EC"/>
            <path d="M 8 ${-r0} L 11 ${-r1 + 6} L 3 ${-r1 + 2} L 2 ${-r0} Z" fill="#AEB9C6"/>
          </g>`;
        }
      }
      return `<g transform="translate(${cx}, ${WY})">
        <circle r="${wellR}" fill="#04060A"/>
        <circle r="${wellR}" fill="none" stroke="${shade(paint, -0.6)}" stroke-width="3" stroke-opacity="0.7"/>
        <circle r="${R}" fill="url(#${uid}-tyre)" stroke="#252B34" stroke-width="2"/>
        <circle r="${R - 5}" fill="none" stroke="#000000" stroke-opacity="0.55" stroke-width="3"/>
        <circle r="${R * 0.82}" fill="none" stroke="#ffffff" stroke-opacity="0.05" stroke-width="5"/>
        <circle r="${r1 + 4}" fill="#0B0E13" stroke="#2A313B" stroke-width="2"/>
        <circle r="${r1}" fill="url(#${uid}-rim)"/>
        ${spokes}
        <circle r="${r0}" fill="${rim === 'steel' ? '#20252C' : '#2A323D'}" stroke="#0A0D12" stroke-width="2"/>
        ${rim === 'steel' ? '' : `<circle r="${r0 * 0.52}" fill="${accent}"/><circle r="${r0 * 0.52}" fill="none" stroke="${glow}" stroke-width="1.5"/>`}
        <circle r="${r1 - 1}" fill="none" stroke="#ffffff" stroke-opacity="0.22" stroke-width="1.5"/>
      </g>`;
    }

    // ---- body surfaces ----
    const sheen = `<g clip-path="url(#${uid}-bodyClip)">
        <rect x="0" y="${K.roofY}" width="900" height="${K.beltY - K.roofY + 46}" fill="url(#${uid}-sheen)"/>
        <polygon points="300,${K.roofY} 420,${K.roofY} 280,${K.bottomY} 160,${K.bottomY}" fill="url(#${uid}-streak)" opacity="0.16"/>
        <polygon points="470,${K.roofY} 520,${K.roofY} 380,${K.bottomY} 330,${K.bottomY}" fill="url(#${uid}-streak)" opacity="0.1"/>
        <rect x="0" y="${K.bottomY - 26}" width="900" height="30" fill="#000000" opacity="0.28"/>
        <path d="M 90 ${K.bottomY - 10} L 810 ${K.bottomY - 10}" stroke="${glow}" stroke-opacity="0.55" stroke-width="3"/>
      </g>`;

    const glassStreaks = `<g clip-path="url(#${uid}-glassClip)">
        <polygon points="330,${K.roofY} 372,${K.roofY} 300,${K.beltY + 6} 262,${K.beltY + 6}" fill="url(#${uid}-streak)" opacity="0.34"/>
        <polygon points="402,${K.roofY} 420,${K.roofY} 356,${K.beltY + 6} 338,${K.beltY + 6}" fill="url(#${uid}-streak)" opacity="0.2"/>
        <path d="M 120 ${K.beltY - 14} L 640 ${K.beltY - 26}" stroke="#9FD4FF" stroke-opacity="0.16" stroke-width="5"/>
      </g>`;

    const pillars = K.pillars.map((d) => `<path d="${d}" fill="${shade(paint, dark ? 0.08 : -0.12)}"/>`).join('');
    const seams = K.seams.map((d) => `<path d="${d}" fill="none" stroke="#000000" stroke-opacity="0.38" stroke-width="2.2" stroke-linecap="round"/>`).join('');
    const handles = K.handles.map(([hx, hy]) => `<rect x="${hx}" y="${hy}" width="36" height="8" rx="4" fill="${shade(paint, dark ? 0.35 : -0.48)}" stroke="#ffffff" stroke-opacity="0.18" stroke-width="1"/>`).join('');

    const bed = K.bed ? `<g>
        <path d="M ${K.bed[0] + 6} ${K.bed[1] + 2} L ${K.bed[2] - 2} ${K.bed[1] + 1}" stroke="${shade(paint, 0.5)}" stroke-width="3" stroke-linecap="round"/>
        <path d="M ${K.bed[0] + 10} ${K.bed[1] + 12} L ${K.bed[2] - 8} ${K.bed[1] + 11}" stroke="#000000" stroke-opacity="0.3" stroke-width="3" stroke-linecap="round"/>
      </g>` : '';

    const mirror = `<g transform="translate(${K.mirror[0]}, ${K.mirror[1]}) rotate(-12)">
        <rect x="-4" y="-9" width="34" height="17" rx="7" fill="${shade(paint, -0.12)}" stroke="#000000" stroke-opacity="0.4" stroke-width="1.5"/>
        <rect x="1" y="-5" width="22" height="5" rx="2.5" fill="#ffffff" opacity="0.22"/>
      </g>`;

    const headGlow = lights
      ? `<ellipse cx="778" cy="236" rx="86" ry="42" fill="url(#${uid}-lamp)"/>
         <rect x="796" y="238" width="150" height="46" rx="23" fill="#CFEBFF" opacity="0.16">
           <animate attributeName="opacity" values="0.16;0.08;0.16" dur="3.6s" repeatCount="indefinite"/>
         </rect>`
      : '';
    const tailGlow = lights
      ? `<ellipse cx="106" cy="260" rx="52" ry="28" fill="#FF3344" opacity="0.28"/>`
      : '';

    const plateRect = plateShow ? (() => {
      const [px, py, pw, ph] = K.plate;
      const fs = ph * 0.6;
      return `<g>
        <rect x="${px}" y="${py}" width="${pw}" height="${ph}" rx="5" fill="${plate.bg}" stroke="#ffffff" stroke-opacity="0.35" stroke-width="1.5"/>
        <rect x="${px}" y="${py}" width="${pw}" height="${ph * 0.26}" rx="5" fill="${plate.band}"/>
        <text x="${px + pw / 2}" y="${py + ph * 0.2}" text-anchor="middle" font-family="Segoe UI, Arial, sans-serif" font-weight="700" font-size="${(ph * 0.17).toFixed(1)}" letter-spacing="1.6" fill="${plate.fg}" opacity="0.85">${plate.label}</text>
        <text x="${px + pw / 2}" y="${py + ph * 0.82}" text-anchor="middle" font-family="Segoe UI, Arial, sans-serif" font-weight="800" font-size="${fs.toFixed(1)}" letter-spacing="0.6" fill="${plate.fg}">${plateText}</text>
      </g>`;
    })() : '';

    const bodyGroup = `
      <path d="${K.body}" fill="url(#${uid}-paint)"/>
      ${sheen}
      ${bed}
      <path d="${K.glass}" fill="url(#${uid}-glass)" stroke="#05080D" stroke-opacity="0.8" stroke-width="3"/>
      ${glassStreaks}
      ${pillars}
      <path d="M ${K.mirror[0] - 150} ${K.beltY + 2} L ${K.mirror[0] + 10} ${K.beltY - 4}" stroke="${shade(paint, 0.55)}" stroke-opacity="0.5" stroke-width="2.4" stroke-linecap="round" fill="none"/>
      ${seams}
      ${handles}
      ${mirror}
      <path d="${K.tail}" fill="url(#${uid}-tl)" stroke="#3A060B" stroke-width="1.5"/>
      <path d="${K.head}" fill="url(#${uid}-hl)" stroke="#9AB7CC" stroke-width="1.5"/>
      ${tailGlow}
      ${headGlow}
      ${plateRect}
    `;

    const outline = `<path d="${K.body}" fill="none" stroke="${edge}" stroke-opacity="0.5" stroke-width="2.2"/></g>`;

    // Reflection: mirrored copy of the lower body + wheels fading into the floor.
    const reflectBody = `<g transform="translate(0, 784) scale(1, -1)" mask="url(#${uid}-reflMask)">
        <path d="${K.body}" fill="${mid}" opacity="0.75"/>
        <circle cx="${K.rearX}" cy="${WY}" r="${R}" fill="#0A0C10"/>
        <circle cx="${K.frontX}" cy="${WY}" r="${R}" fill="#0A0C10"/>
        <circle cx="${K.rearX}" cy="${WY}" r="${R * 0.62}" fill="#9AA6B5" opacity="0.6"/>
        <circle cx="${K.frontX}" cy="${WY}" r="${R * 0.62}" fill="#9AA6B5" opacity="0.6"/>
      </g>`;

    return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 900 520" role="img" aria-label="Studio-lit car illustration">
  <defs>${defs.join('')}</defs>
  <ellipse cx="452" cy="398" rx="360" ry="24" fill="url(#${uid}-shadow)"/>
  <ellipse cx="452" cy="394" rx="300" ry="20" fill="url(#${uid}-glow)"/>
  ${reflectBody}
  <g>
    ${bodyGroup}
    <path d="${K.body}" fill="none" stroke="${edge}" stroke-opacity="0.5" stroke-width="2.2"/>
  </g>
  ${wheel(K.rearX)}
  ${wheel(K.frontX)}
</svg>`;
  }

  return { svg, shade, KINDS, PLATES };
});
