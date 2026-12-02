// all-Sensors mockups — synthetic data + tiny SVG renderers (strip chart, sparkline, map, dial).
// Everything draws with CSS variables so one renderer works in every theme.
const M = (() => {
  let seed = 7;
  const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
  const gauss = () => (rnd() + rnd() + rnd() - 1.5) / 1.5;
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  const smooth = (a, k) => a.map((_, i) => { let s = 0, n = 0; for (let j = i - k; j <= i + k; j++) if (a[j] != null) { s += a[j]; n++; } return n ? s / n : null; });

  // ---------------- 24 h of background logging, 5-minute schedule ----------------
  function genDay() {
    const N = 289, t = [], press = [], btemp = [], bpct = [], lux = [], db = [];
    let pct = 64;
    for (let i = 0; i < N; i++) {
      const min = i * 5, hr = min / 60;
      t.push(min);
      // front arriving late afternoon: 30.12 -> 29.74 inHg, plus the semi-diurnal tide
      press.push(30.17 - 0.50 / (1 + Math.exp(-(i - 250) / 18)) + 0.018 * Math.sin(2 * Math.PI * (hr - 4) / 12) + gauss() * 0.003);
      const charging = hr < 6.5 || (hr > 17.5 && hr < 18.6);
      pct = charging ? Math.min(100, pct + 1.6) : pct - (hr > 7 && hr < 22 ? 0.42 : 0.12);
      bpct.push(Math.round(pct));
      btemp.push(24 + (hr > 8 && hr < 20 ? 4 * Math.sin(Math.PI * (hr - 8) / 12) : 0) + (charging && pct < 99 ? 6 : 0) + gauss() * 0.6);
      const sun = hr > 6.8 && hr < 17.6 ? Math.sin(Math.PI * (hr - 6.8) / 10.8) : 0;
      const cloud = 1 - 0.7 / (1 + Math.exp(-(hr - 14) / 0.6));
      lux.push(sun > 0 ? Math.max(15, 22000 * sun * sun * cloud * (0.7 + 0.3 * rnd())) : (hr > 18 && hr < 23 ? 280 + 40 * gauss() : 0.5 + rnd()));
      const busy = hr > 7 && hr < 22 ? 1 : 0;
      db.push(hr > 0.5 && hr < 6 ? null : 34 + 16 * busy + (hr > 12 && hr < 13 ? 12 : 0) + gauss() * 5); // null = quiet hours (mic off)
    }
    return { N, t, press, btemp: smooth(btemp, 2), bpct, lux: smooth(lux, 1), db: smooth(db, 1) };
  }

  // ---------------- a 50-minute bike ride, 20 s schedule, geotagged ----------------
  function genRide() {
    const W = [[.08,.86],[.18,.78],[.22,.62],[.34,.55],[.42,.40],[.38,.26],[.50,.14],[.66,.18],[.78,.30],[.86,.46],[.80,.62],[.66,.70],[.56,.82],[.40,.88],[.24,.92],[.10,.88]];
    // densify waypoints (Catmull-Rom) -> polyline with cumulative length
    const P = [];
    for (let k = 0; k < W.length - 1; k++) {
      const p0 = W[Math.max(0, k - 1)], p1 = W[k], p2 = W[k + 1], p3 = W[Math.min(W.length - 1, k + 2)];
      for (let s = 0; s < 1; s += 0.05) {
        const s2 = s * s, s3 = s2 * s, f = (a, b, c, d) => 0.5 * (2 * b + (-a + c) * s + (2 * a - 5 * b + 4 * c - d) * s2 + (-a + 3 * b - 3 * c + d) * s3);
        P.push([f(p0[0], p1[0], p2[0], p3[0]), f(p0[1], p1[1], p2[1], p3[1])]);
      }
    }
    P.push(W[W.length - 1]);
    const L = [0]; for (let k = 1; k < P.length; k++) L.push(L[k - 1] + Math.hypot(P[k][0] - P[k - 1][0], P[k][1] - P[k - 1][1]));
    const D = 14200; // metres
    const elevAt = s => 190 + 48 * Math.sin(2 * Math.PI * s / D * 1.4 - .6) + 18 * Math.sin(2 * Math.PI * s / D * 4.1) ;
    const N = 151, dt = 20, out = { N, t: [], x: [], y: [], elev: [], speed: [], slope: [], press: [], pressSL: [] };
    let s = 0;
    for (let i = 0; i < N; i++) {
      const slope = (elevAt(s + 5) - elevAt(s - 5)) / 10 * 100;
      let v = clamp(19 - slope * 1.1 + gauss() * 1.2, 6, 34);           // km/h
      if ((i > 38 && i < 42) || (i > 104 && i < 107)) v = 0;           // traffic lights
      const u = clamp(s / D, 0, 1) * L[L.length - 1];
      let k = 1; while (k < L.length - 1 && L[k] < u) k++;
      const f = (u - L[k - 1]) / (L[k] - L[k - 1] || 1);
      out.x.push(P[k - 1][0] + (P[k][0] - P[k - 1][0]) * f);
      out.y.push(P[k - 1][1] + (P[k][1] - P[k - 1][1]) * f);
      const h = elevAt(s) + gauss() * 0.6;
      const sl = 29.90 - 0.03 * i / N;
      out.t.push(14 * 60 + 5 + i * dt / 60);
      out.elev.push(h * 3.281);                          // ft
      out.speed.push(v * 0.6214);                        // mph
      out.slope.push(slope);
      out.press.push(sl * Math.pow(1 - 2.25577e-5 * h, 5.25588) + gauss() * 0.002); // station pressure
      out.pressSL.push(sl + gauss() * 0.002);
      s += v / 3.6 * dt;
    }
    out.slope = smooth(out.slope, 2);
    return out;
  }

  const day = genDay(), ride = genRide();

  // ---------------- formatting ----------------
  const hhmm = m => { m = ((m % 1440) + 1440) % 1440; let h = Math.floor(m / 60), mm = Math.floor(m % 60); const ap = h < 12 ? 'AM' : 'PM'; h = h % 12 || 12; return `${h}:${String(mm).padStart(2, '0')} ${ap}`; };
  const hTick = m => { let h = Math.floor(m / 60) % 24; const ap = h < 12 ? 'a' : 'p'; h = h % 12 || 12; return h + ap; };
  const fmt = (v, d) => v == null ? '—' : v.toLocaleString('en-US', { minimumFractionDigits: d, maximumFractionDigits: d });

  // ---------------- strip chart ----------------
  // o = { w, h, series:[{v, c:'--c-press', axis:'left'|'right'|none, d:decimals, log, fill, dash, range:[a,b]}], cursor, xticks:[[i,label]], padL, padR, grid }
  function strip(el, o) {
    const W = o.w, H = o.h, pl = o.padL ?? 38, pr = o.padR ?? 8, pt = 6, pb = o.xticks ? 16 : 4, grid = o.grid ?? 3;
    const N = o.series[0].v.length, X = i => pl + (W - pl - pr) * i / (N - 1);
    let s = '';
    for (let k = 0; k <= grid; k++) { const y = pt + (H - pt - pb) * k / grid; s += `<line x1="${pl}" x2="${W - pr}" y1="${y}" y2="${y}" style="stroke:var(--line)" stroke-width="1"/>`; }
    const dots = [];
    o.series.forEach(se => {
      const tf = se.log ? v => Math.log10(Math.max(1, v)) : v => v;
      const vals = se.v.filter(v => v != null).map(tf);
      let [a, b] = se.range ? se.range.map(tf) : [Math.min(...vals), Math.max(...vals)];
      if (!se.range) { const p = (b - a) * 0.08 || 1; a -= p; b += p; }
      const Y = v => pt + (H - pt - pb) * (1 - (tf(v) - a) / (b - a));
      let d = '', pen = false;
      se.v.forEach((v, i) => { if (v == null) { pen = false; return; } d += (pen ? 'L' : 'M') + X(i).toFixed(1) + ' ' + Y(v).toFixed(1); pen = true; });
      if (se.fill) {
        const first = se.v.findIndex(v => v != null);
        s += `<path d="${d} L${X(N - 1)} ${H - pb} L${X(first)} ${H - pb} Z" style="fill:var(${se.c});opacity:.13"/>`;
      }
      s += `<path d="${d}" fill="none" style="stroke:var(${se.c});stroke-width:var(--lw)" stroke-linejoin="round" ${se.dash ? `stroke-dasharray="${se.dash}"` : ''}/>`;
      if (se.axis) for (let k = 0; k <= grid; k++) {
        const vv = b - (b - a) * k / grid, val = se.log ? Math.pow(10, vv) : vv, y = pt + (H - pt - pb) * k / grid;
        const txt = se.log ? (val >= 1000 ? Math.round(val / 1000) + 'k' : Math.round(val)) : fmt(val, se.d ?? 0);
        s += se.axis === 'left' ? `<text class="axis" x="${pl - 4}" y="${y + 3.5}" text-anchor="end" style="fill:var(${se.c})">${txt}</text>`
                                : `<text class="axis" x="${W - pr + 4}" y="${y + 3.5}" style="fill:var(${se.c})">${txt}</text>`;
      }
      if (o.cursor != null && se.v[o.cursor] != null) dots.push(`<circle cx="${X(o.cursor)}" cy="${Y(se.v[o.cursor])}" r="4.5" style="fill:var(${se.c});stroke:var(--bg)" stroke-width="2"/>`);
    });
    if (o.xticks) o.xticks.forEach(([i, lab]) => { s += `<text class="axis" x="${X(i)}" y="${H - 3}" text-anchor="${i === N - 1 ? 'end' : i === 0 ? 'start' : 'middle'}">${lab}</text>`; });
    if (o.cursor != null) s += `<line x1="${X(o.cursor)}" x2="${X(o.cursor)}" y1="${pt - 4}" y2="${H - pb}" style="stroke:var(--on)" stroke-width="1.2" opacity=".55" stroke-dasharray="3 3"/>`;
    s += dots.join('');
    el.setAttribute('viewBox', `0 0 ${W} ${H}`); el.setAttribute('width', W); el.setAttribute('height', H);
    el.innerHTML = s;
    el._geom = { pl, pr, W, N };
  }

  function spark(el, v, c, w = 120, h = 34) { strip(el, { w, h, padL: 2, padR: 2, grid: 0, series: [{ v, c, fill: true }] }); }

  // ---------------- map (fake OSM-style base + value-coloured track) ----------------
  const RAMP = ['#3b528b', '#21918c', '#5ec962', '#c2df23', '#fde725']; // viridis slice, colour-blind safe
  const ramp = f => { f = clamp(f, 0, 1) * (RAMP.length - 1); const k = Math.min(RAMP.length - 2, Math.floor(f)), g = f - k;
    const a = RAMP[k].match(/\w\w/g).map(x => parseInt(x, 16)), b = RAMP[k + 1].match(/\w\w/g).map(x => parseInt(x, 16));
    return `rgb(${a.map((x, j) => Math.round(x + (b[j] - x) * g)).join(',')})`; };

  function map(el, o) {
    const W = o.w, H = o.h, r = o.data, key = o.value || 'press', vals = r[key];
    const lo = Math.min(...vals), hi = Math.max(...vals), [bl, bt, br, bb] = o.box || [0, 0, 0, 0], PX = i => bl + r.x[i] * (W - bl - br), PY = i => bt + r.y[i] * (H - bt - bb);
    let s = `<rect width="${W}" height="${H}" style="fill:var(--map-land)"/>`;
    s += `<path d="M${W * .58} 0 C ${W * .52} ${H * .25}, ${W * .70} ${H * .42}, ${W * .62} ${H * .62} S ${W * .70} ${H * .9}, ${W * .66} ${H}" fill="none" style="stroke:var(--map-water)" stroke-width="${W * .05}"/>`;
    s += `<path d="M${W * .05} ${H * .1} h${W * .22} v${H * .22} h-${W * .22}z M${W * .74} ${H * .66} h${W * .2} v${H * .16} h-${W * .2}z" style="fill:var(--map-park)"/>`;
    for (let k = 1; k < 9; k++) s += `<line x1="0" x2="${W}" y1="${H * k / 9 + 6 * Math.sin(k)}" y2="${H * k / 9 - 8 * Math.cos(k)}" style="stroke:var(--map-road)" stroke-width="${k % 3 ? 1.5 : 4}"/>`;
    for (let k = 1; k < 7; k++) s += `<line y1="0" y2="${H}" x1="${W * k / 7 + 5 * Math.cos(k)}" x2="${W * k / 7 - 9 * Math.sin(k)}" style="stroke:var(--map-road)" stroke-width="${k % 3 ? 1.5 : 4}"/>`;
    s += `<text x="${W * .08}" y="${H * .2}" font-size="10" style="fill:var(--map-label)">Riverside Park</text><text x="${W * .64}" y="${H * .2}" font-size="10" font-style="italic" style="fill:var(--map-label)">Mill Creek</text>`;
    // track casing + coloured segments
    let d = ''; for (let i = 0; i < r.N; i++) d += (i ? 'L' : 'M') + PX(i).toFixed(1) + ' ' + PY(i).toFixed(1);
    s += `<path d="${d}" fill="none" stroke="rgba(0,0,0,.6)" stroke-width="${o.thick ? 10 : 7}" stroke-linecap="round" stroke-linejoin="round"/>`;
    for (let i = 1; i < r.N; i++) s += `<line x1="${PX(i - 1)}" y1="${PY(i - 1)}" x2="${PX(i)}" y2="${PY(i)}" stroke="${ramp((vals[i] - lo) / (hi - lo))}" stroke-width="${o.thick ? 6 : 4}" stroke-linecap="round"/>`;
    for (let i = 0; i < r.N; i += 10) s += `<circle cx="${PX(i)}" cy="${PY(i)}" r="2" fill="#fff" opacity=".8"/>`;
    s += `<circle cx="${PX(0)}" cy="${PY(0)}" r="6" fill="#2e7d32" stroke="#fff" stroke-width="2"/><rect x="${PX(r.N - 1) - 5}" y="${PY(r.N - 1) - 5}" width="10" height="10" fill="#c62828" stroke="#fff" stroke-width="2"/>`;
    if (o.cursor != null) { const i = o.cursor;
      s += `<circle cx="${PX(i)}" cy="${PY(i)}" r="13" style="fill:var(--pri)" opacity=".25"/><circle cx="${PX(i)}" cy="${PY(i)}" r="7" style="fill:var(--pri);stroke:var(--bg)" stroke-width="3"/>`; }
    // legend
    if (o.legend !== false) {
      const lw = 120, lx = o.legendXY ? o.legendXY[0] : 10, ly = o.legendXY ? o.legendXY[1] : H - 26;
      s += `<rect x="${lx - 6}" y="${ly - 16}" width="${lw + 12}" height="38" rx="8" style="fill:var(--card)" opacity=".92"/>`;
      for (let k = 0; k < 24; k++) s += `<rect x="${lx + k * lw / 24}" y="${ly}" width="${lw / 24 + .5}" height="7" fill="${ramp(k / 23)}"/>`;
      s += `<text x="${lx}" y="${ly - 4}" font-size="9.5" style="fill:var(--on2)">${o.legendTitle || key}</text>`;
      s += `<text x="${lx}" y="${ly + 17}" font-size="9.5" style="fill:var(--on2)" font-family="Menlo">${fmt(lo, o.d ?? 2)}</text><text x="${lx + lw}" y="${ly + 17}" font-size="9.5" text-anchor="end" style="fill:var(--on2)" font-family="Menlo">${fmt(hi, o.d ?? 2)}</text>`;
    }
    el.setAttribute('viewBox', `0 0 ${W} ${H}`); el.setAttribute('width', W); el.setAttribute('height', H);
    el.innerHTML = s;
    el._px = PX; el._py = PY; el._near = (px, py) => { let best = 0, bd = 1e9; for (let i = 0; i < r.N; i++) { const dd = (PX(i) - px) ** 2 + (PY(i) - py) ** 2; if (dd < bd) { bd = dd; best = i; } } return best; };
  }

  // ---------------- analog-style barometer dial (glance screen) ----------------
  function dial(el, o) {
    const W = o.w, H = o.h, cx = W / 2, cy = H * .55, R = W * .36, a0 = -220, a1 = 40, lo = 28.6, hi = 31.0;
    const A = v => (a0 + (a1 - a0) * (v - lo) / (hi - lo)) * Math.PI / 180, pt = (v, rr) => [cx + rr * Math.cos(A(v)), cy + rr * Math.sin(A(v))];
    let s = '';
    const arc = (v0, v1, rr, c, w) => { const [x0, y0] = pt(v0, rr), [x1, y1] = pt(v1, rr); return `<path d="M${x0} ${y0} A${rr} ${rr} 0 ${(v1 - v0) / (hi - lo) * 260 > 180 ? 1 : 0} 1 ${x1} ${y1}" fill="none" style="stroke:${c}" stroke-width="${w}"/>`; };
    s += arc(lo, hi, R, 'var(--card2)', 14);
    s += arc(lo, 29.5, R, 'var(--c-btemp)', 14) + arc(29.5, 30.2, R, 'var(--c-bpct)', 14) + arc(30.2, hi, R, 'var(--c-speed)', 14);
    for (let v = 28.6; v <= 31.001; v += 0.1) { const big = Math.abs(v * 2 - Math.round(v * 2)) < .01; const [x0, y0] = pt(v, R - 12), [x1, y1] = pt(v, R - (big ? 26 : 18));
      s += `<line x1="${x0}" y1="${y0}" x2="${x1}" y2="${y1}" style="stroke:var(--on)" stroke-width="${big ? 3 : 1.5}"/>`;
      if (big) { const [tx, ty] = pt(v, R - 46); s += `<text x="${tx}" y="${ty + 6}" text-anchor="middle" font-size="16" font-weight="600" style="fill:var(--on)">${v.toFixed(1)}</text>`; } }
    [['STORMY', 28.9], ['RAIN', 29.4], ['CHANGE', 29.85], ['FAIR', 30.3], ['DRY', 30.75]].forEach(([w, v]) => { const [tx, ty] = pt(v, R + 18); s += `<text x="${tx}" y="${ty + 5}" text-anchor="${tx < cx - R * .6 ? 'end' : tx > cx + R * .6 ? 'start' : 'middle'}" font-size="12.5" font-weight="700" style="fill:var(--on2)">${w}</text>`; });
    const needle = (v, c, w, len) => { const [x, y] = pt(v, len); return `<line x1="${cx}" y1="${cy}" x2="${x}" y2="${y}" style="stroke:${c}" stroke-width="${w}" stroke-linecap="round"/>`; };
    s += needle(o.ref, 'var(--dim)', 4, R - 20).replace('/>', ' stroke-dasharray="6 5"/>');
    s += needle(o.value, 'var(--pri)', 7, R - 16) + `<circle cx="${cx}" cy="${cy}" r="12" style="fill:var(--pri)"/>`;
    el.setAttribute('viewBox', `0 0 ${W} ${H}`); el.setAttribute('width', W); el.setAttribute('height', H);
    el.innerHTML = s;
  }

  // ---------------- linked cursor: hover any chart or map in a group ----------------
  const groups = {};
  function link(name, init, render) { (groups[name] ||= { cur: init, fns: [] }).fns.push(render); render(groups[name].cur); }
  function set(name, i) { const g = groups[name]; if (!g || g.cur === i) return; g.cur = i; g.fns.forEach(f => f(i)); }
  function hoverStrip(el, name) {
    el.addEventListener('mousemove', e => { const g = el._geom, b = el.getBoundingClientRect(), x = (e.clientX - b.left) * g.W / b.width;
      set(name, clamp(Math.round((x - g.pl) / (g.W - g.pl - g.pr) * (g.N - 1)), 0, g.N - 1)); });
  }
  function hoverMap(el, name) {
    el.addEventListener('mousemove', e => { const b = el.getBoundingClientRect(), vb = el.viewBox.baseVal;
      set(name, el._near((e.clientX - b.left) * vb.width / b.width, (e.clientY - b.top) * vb.height / b.height)); });
  }

  return { day, ride, strip, spark, map, dial, link, set, hoverStrip, hoverMap, hhmm, hTick, fmt, ramp };
})();
