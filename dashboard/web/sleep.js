// open_oura — sleep history: long-range sleep analysis from /api/summary nights.
// Night rows -> sessions (clustering) -> stats -> charts. All computation is local.
(() => {
"use strict";
const $ = (id) => document.getElementById(id);
const DAY = 86400;
let TZ = new Date().getTimezoneOffset() / -60; // hours east, like the rest of the app
const loc = (u) => u + TZ * 3600;
const hf = (u) => (((loc(u) % DAY) + DAY) % DAY) / 3600; // local hour-of-day 0..24
const wrapNight = (h) => (h >= 12 ? h - 24 : h); // shift evening hours negative for stats
const fmtH = (h) => { h = ((h % 24) + 24) % 24; const m = Math.round((h % 1) * 60) % 60; return String(Math.floor(h)).padStart(2, "0") + ":" + String(m).padStart(2, "0"); };

// ---------- stats helpers ----------
const mean = (a) => a.reduce((s, x) => s + x, 0) / a.length;
const median = (a) => q(a, 0.5);
const q = (a, p) => { const s = [...a].sort((x, y) => x - y); return s[Math.min(s.length - 1, Math.floor(p * s.length))]; };
const pstd = (a) => { const m = mean(a); return Math.sqrt(a.reduce((s, x) => s + (x - m) * (x - m), 0) / a.length); };

// ---------- session building (mirrors the analyzed pipeline) ----------
function intervalsOf(n) {
  const s = n.start_unix, e = n.end_unix;
  const sf = n.stages_full || n.stages || [];
  if (!sf.length) return [];
  const t0 = n.stages_t0_unix || s;
  const bl = (e - s) / sf.length;
  const iv = [];
  let cur = null;
  for (let i = 0; i < sf.length; i++) {
    const asleep = sf[i] === 1 || sf[i] === 2 || sf[i] === 3; // 1 deep, 2 light, 3 REM, 4 awake
    if (asleep && cur === null) cur = t0 + i * bl;
    if ((!asleep || i === sf.length - 1) && cur !== null) { iv.push([cur, t0 + (i + 1) * bl]); cur = null; }
  }
  return iv;
}

function buildSessions(rawNights) {
  const rows = [];
  for (const n of rawNights) {
    const s = n.start_unix, e = n.end_unix, inH = (e - s) / 3600;
    const iv = intervalsOf(n);
    if (!iv.length) continue;
    const bedH = hf(s);
    if (!((bedH >= 17 || bedH < 8) && inH >= 2.5)) continue; // daytime naps stay out of night stats
    rows.push({ s, e, iv, score: (n.sleep_score || {}).score, hrv: n.hrv_ms, rhr: n.rhr });
  }
  rows.sort((a, b) => a.s - b.s);
  const clusters = [];
  for (const r of rows) {
    if (clusters.length && r.s - clusters[clusters.length - 1][clusters[clusters.length - 1].length - 1].e < 10 * 3600)
      clusters[clusters.length - 1].push(r);
    else clusters.push([r]);
  }
  const sessions = [];
  for (const cl of clusters) {
    const ivs = cl.flatMap((r) => r.iv).sort((a, b) => a[0] - b[0]);
    const dur = ivs.reduce((s2, x) => s2 + (x[1] - x[0]), 0) / 3600;
    if (dur < 1) continue;
    const blocks = [];
    for (const [a, b] of ivs) {
      if (blocks.length && a - blocks[blocks.length - 1][blocks[blocks.length - 1].length - 1][1] < 2 * 3600)
        blocks[blocks.length - 1].push([a, b]);
      else blocks.push([[a, b]]);
    }
    const blk = blocks.reduce((x, y) => (y.reduce((s2, v) => s2 + v[1] - v[0], 0) > x.reduce((s2, v) => s2 + v[1] - v[0], 0) ? y : x));
    const g = cl.find((r) => r.score) || cl[0];
    sessions.push({
      m0: blk[0][0], m1: blk[blk.length - 1][1], dur, iv: ivs,
      bedH: hf(blk[0][0]), wakeH: hf(blk[blk.length - 1][1]),
      dow: new Date(loc(blk[0][0]) * 1000).getUTCDay(),
      date: new Date(loc(blk[0][0]) * 1000).toISOString().slice(0, 10),
      score: g.score, hrv: g.hrv, rhr: g.rhr,
    });
  }
  sessions.sort((a, b) => a.m0 - b.m0);
  return sessions;
}

// ---------- analysis ----------
function analyze(ss) {
  const mid = ss.map((n) => wrapNight(hf(n.m0 + (n.m1 - n.m0) / 2)));
  const bed = ss.map((n) => wrapNight(n.bedH));
  const wake = ss.map((n) => wrapNight(n.wakeH));
  const dur = ss.map((n) => n.dur);
  const r = {
    n: ss.length, first: ss[0].date, last: ss[ss.length - 1].date,
    durMed: median(dur), durMean: mean(dur), durP25: q(dur, 0.25), durP90: q(dur, 0.9),
    pctGe7: Math.round((100 * dur.filter((d) => d >= 7).length) / dur.length),
    pctLt6: Math.round((100 * dur.filter((d) => d < 6).length) / dur.length),
    bedMed: median(bed), bedP10: q(bed, 0.1), bedP90: q(bed, 0.9), bedStd: pstd(bed),
    wakeMed: median(wake), wakeP10: q(wake, 0.1), wakeP90: q(wake, 0.9), wakeStd: pstd(wake),
    midMed: median(mid),
  };
  const corr = (a, b) => {
    const m1 = mean(a), m2 = mean(b);
    const n1 = a.reduce((s, x) => s + (x - m1) * (x - m1), 0), n2 = b.reduce((s, x) => s + (x - m2) * (x - m2), 0);
    return a.reduce((s, x, i) => s + (x - m1) * (b[i] - m2), 0) / Math.sqrt(n1 * n2);
  };
  const xs = ss.filter((n) => n.score), x1 = xs.map((n) => n.dur), x2 = xs.map((n) => n.score);
  r.rDurScore = corr(x1, x2);
  const best = ss.filter((n) => (n.score || 0) >= 85).map((n) => n.dur);
  r.bestDurMed = best.length ? median(best) : r.durP90;
  r.idealBed = r.wakeMed - r.bestDurMed;
  r.bins = [];
  for (const [lo, hi] of [[4, 5.5], [5.5, 6.5], [6.5, 7.2], [7.2, 9]]) {
    const g = ss.filter((n) => n.score && n.dur >= lo && n.dur < hi);
    if (g.length >= 3) r.bins.push({ x: (lo + hi) / 2, lo: lo.toFixed(1).replace('.0',''), hi: hi.toFixed(1).replace('.0',''), score: mean(g.map((n) => n.score)), n: g.length });
  }
  r.dows = [];
  for (let d = 0; d < 7; d++) {
    const g = ss.filter((n) => n.dow === d);
    if (g.length) r.dows.push({ d, n: g.length, dur: median(g.map((x) => x.dur)), bed: median(g.map((x) => wrapNight(x.bedH))) });
  }
  r.roll = ss.map((_, i) => mean(ss.slice(Math.max(0, i - 6), i + 1).map((x) => x.dur)));
  const dates = [...new Set(ss.map((n) => n.date))].sort();
  r.dates = dates; r.sessions = ss.length;
  r.midTrend = (() => { const mo = {}; ss.forEach((n, i) => (mo[n.date.slice(0, 7)] ||= []).push(mid[i])); return Object.entries(mo).map(([m, v]) => ({ m, mid: median(v), dur: mean(ss.filter((n) => n.date.startsWith(m)).map((n) => n.dur)) })).sort(); })();
  return r;
}

// ---------- chart primitives ----------
const NS = "http://www.w3.org/2000/svg";
function el(name, attrs, parent) { const e = document.createElementNS(NS, name); for (const k in attrs) e.setAttribute(k, attrs[k]); if (parent) parent.appendChild(e); return e; }
const cs = getComputedStyle(document.documentElement);
const fg = () => (cs.getPropertyValue("--text").trim() || "#1a1a1a");
const mut = () => (cs.getPropertyValue("--muted").trim() || "#777");
const acc = () => (cs.getPropertyValue("--accent").trim() || "#3972e6");
const bd = () => (cs.getPropertyValue("--line").trim() || "#ddd");
const GOOD = "#30a46c"; // the standalone report palette: green = at goal
const WARN = "#e5484d"; // red = 7-night average trace
const BLUE = "#3972e6"; // body clock: actual window
let TIP = null;
function tipEl() {
  if (!TIP) {
    TIP = document.getElementById('sl-tip');
    if (!TIP) { TIP = document.createElement('div'); TIP.id = 'sl-tip'; TIP.className = 'sl-tip'; document.body.appendChild(TIP); }
    TIP.hidden = true;
  }
  return TIP;
}
function attachTip(node, html) {
  const t = tipEl();
  node.addEventListener('pointerenter', () => { t.innerHTML = html; t.hidden = false; });
  node.addEventListener('pointermove', (e) => {
    const pad = 14, w = t.offsetWidth, h = t.offsetHeight;
    let x = e.clientX + pad, y = e.clientY + pad;
    if (x + w > innerWidth - 8) x = e.clientX - w - pad;
    if (y + h > innerHeight - 8) y = e.clientY - h - pad;
    t.style.left = x + 'px'; t.style.top = y + 'px';
  });
  node.addEventListener('pointerleave', () => { t.hidden = true; });
}
const WD = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];
const hhmm = (h) => { const m = Math.round((h % 1) * 60); return Math.floor(h) + "h" + String(m).padStart(2, "0"); };
function nightTip(n) {
  const envH = (n.m1 - n.m0) / 3600;
  const onset = hf(n.iv[0][0]), finalWake = hf(n.iv[n.iv.length - 1][1]);
  const gaps = n.iv.length > 1 ? n.iv.length - 1 : 0;
  const rows = [
    ['<span class="tt-h">' + n.date + ' \u00b7 ' + WD[n.dow] + '</span>', ''],
    ['asleep', hhmm(n.dur)],
    ['in bed', fmtH(n.bedH) + '\u2013' + fmtH(n.wakeH) + ' (' + hhmm(envH) + ')'],
    ['sleep on / wake', fmtH(onset) + ' / ' + fmtH(finalWake)],
    ['awake gaps in bed', String(gaps)],
  ];
  if (n.score) rows.push(['sleep score', String(Math.round(n.score))]);
  if (n.hrv) rows.push(['HRV \u00b7 RHR', n.hrv + ' ms' + (n.rhr ? ' \u00b7 ' + Math.round(n.rhr) + ' bpm' : '')]);
  let html = '<table>';
  for (const [a, b] of rows) {
    if (b === '') html += '<tr><td colspan="2">' + a + '</td></tr>';
    else html += '<tr><td class="tt-mut">' + a + '</td><td>' + b + '</td></tr>';
  }
  return html + '</table>';
}
function grid(s, x0, x1, y0, y1, vs, labels) {
  vs.forEach((v, i) => {
    const y = y0 + (y1 - y0) * (1 - v);
    el("line", { x1: x0, x2: x1, y1: y, y2: y, stroke: bd() }, s);
    const t = el("text", { x: x0 - 6, y: y + 4, "text-anchor": "end", "font-size": 11, fill: mut() }, s);
    t.textContent = labels[i];
  });
}
const AX0 = 17, AXH = 20; // clock axis: 17:00 -> 13:00
const pos = (h) => { const v = (((h - AX0) % 24) + 24) % 24; return v > AXH ? null : v / AXH; };

function chartTiming(ss) {
  const host = $("sl-timing"); host.textContent = "";
  const W = Math.max(640, ss.length * 15 + 60), H = 460, x0 = 52, x1 = W - 14, y0 = 14, y1 = H - 30;
  const s = el("svg", { viewBox: `0 0 ${W} ${H}`, role: "img", "aria-label": "Sleep timing chart" }, host);
  for (let v = 0; v <= 1.001; v += 0.1) {
    const y = y0 + (y1 - y0) * v;
    el("line", { x1: x0, x2: x1, y1: y, y2: y, stroke: bd() }, s);
    const t = el("text", { x: x0 - 6, y: y + 4, "text-anchor": "end", "font-size": 11, fill: mut() }, s);
    const hh = (AX0 + v * AXH) % 24; t.textContent = String(Math.floor(hh)).padStart(2, "0") + ":00";
  }
  const bw = (x1 - x0) / ss.length;
  ss.forEach((n, i) => {
    const x = x0 + i * bw;
    const es = pos(n.bedH), ee = pos(n.wakeH);
    if (es !== null && ee !== null && ee > es)
      el("rect", { x: x + bw * 0.12, y: y0 + (y1 - y0) * es, width: bw * 0.76, height: (y1 - y0) * (ee - es), fill: acc(), opacity: 0.22 }, s);
    let out = [];
    for (const [a, b] of n.iv) {
      const pa = pos(hf(a)), pb = pos(hf(b));
      if (pa === null) continue;
      const pb2 = pb === null || pb < pa ? pa + 0.002 : pb;
      if (out.length && pa - out[out.length - 1][1] < 0.0021) out[out.length - 1][1] = Math.max(out[out.length - 1][1], pb2);
      else out.push([pa, pb2]);
    }
    out.forEach((iv) => el("rect", { x: x + bw * 0.18, y: y0 + (y1 - y0) * iv[0], width: bw * 0.64, height: Math.max(1, (y1 - y0) * (iv[1] - iv[0])), fill: acc() }, s));
    if (i % 5 === 0) { const t = el("text", { x: x + bw / 2, y: H - 12, "text-anchor": "middle", "font-size": 10.5, fill: mut() }, s); t.textContent = n.date.slice(5); }
    const hov = el("rect", { x: x, y: y0, width: bw, height: y1 - y0, fill: "transparent" }, s); attachTip(hov, nightTip(n));
  });
}

function chartDur(ss, roll) {
  const host = $("sl-dur"); host.textContent = "";
  const W = 900, H = 300, x0 = 34, x1 = W - 10, y0 = 14, y1 = H - 30, maxv = 9.5;
  const s = el("svg", { viewBox: `0 0 ${W} ${H}`, role: "img", "aria-label": "Sleep duration per night" }, host);
  const Y = (v) => y0 + (y1 - y0) * (1 - v / maxv);
  grid(s, x0, x1, y0, y1, [2 / 9.5, 4 / 9.5, 6 / 9.5, 8 / 9.5], ["2", "4", "6", "8"]);
  const bw = (x1 - x0) / ss.length;
  ss.forEach((n, i) => el("rect", { x: x0 + i * bw + 1, y: Y(n.dur), width: Math.max(1, bw - 2), height: Y(0) - Y(n.dur), fill: n.dur >= 7 ? GOOD : n.dur < 6 ? WARN : acc(), opacity: 0.9 }, s));
  el("rect", { x: x0, y: Y(7.5), width: x1 - x0, height: Y(7) - Y(7.5), fill: GOOD, opacity: 0.12 }, s);
  el("line", { x1: x0, x2: x1, y1: Y(7), y2: Y(7), stroke: GOOD, "stroke-dasharray": "4 4" }, s);
  el("path", { d: roll.map((v, i) => (i ? "L" : "M") + (x0 + i * bw + bw / 2) + "," + Y(v)).join(""), fill: "none", stroke: WARN, "stroke-width": 2 }, s);
  ss.forEach((n, i) => { if (i % 5 === 0) { const t = el("text", { x: x0 + i * bw + bw / 2, y: H - 12, "text-anchor": "middle", "font-size": 10.5, fill: mut() }, s); t.textContent = n.date.slice(5); } });
  ss.forEach((n, i) => {
    const hov = el("rect", { x: x0 + i * bw, y: y0, width: bw, height: y1 - y0, fill: "transparent" }, s);
    attachTip(hov, nightTip(n) + '<div class="tt-mut" style="margin-top:4px">7-night average: ' + roll[i].toFixed(2) + ' h</div>');
  });
}

function chartClock(R) {
  const host = $("sl-clock"); host.textContent = "";
  const size = 340, cx = size / 2, cy = size / 2, Rr = 140;
  const s = el("svg", { viewBox: `0 0 ${size} ${size}`, role: "img", "aria-label": "Body clock" }, host);
  const pt = (h, r) => { const a = (h / 24) * 2 * Math.PI - Math.PI / 2; return [cx + r * Math.cos(a), cy + r * Math.sin(a)]; };
  const arc = (h0, h1, r, col, op) => {
    const sweep = (((h1 - h0) % 24) + 24) % 24; h1 = h0 + sweep;
    const [ax, ay] = pt(h0, r), [bx, by] = pt(h1, r);
    return el("path", { d: `M${ax},${ay} A${r},${r} 0 ${sweep > 12 ? 1 : 0} 1 ${bx},${by}`, fill: "none", stroke: col, "stroke-width": 14, opacity: op, "stroke-linecap": "round" }, s);
  };
  for (let h = 0; h < 24; h += 3) {
    const [ax, ay] = pt(h, Rr + 12), [bx, by] = pt(h, Rr + 4);
    el("line", { x1: ax, y1: ay, x2: bx, y2: by, stroke: mut() }, s);
    const [tx, ty] = pt(h, Rr + 26); const t = el("text", { x: tx, y: ty + 4, "text-anchor": "middle", "font-size": 11, fill: mut() }, s); t.textContent = String(h).padStart(2, "0");
  }
  attachTip(arc(R.bedMed, R.wakeMed, Rr, BLUE, 0.95), "<span class='tt-h'>actual median window</span><table><tr><td class='tt-mut'>in bed</td><td>" + fmtH(R.bedMed) + "\u2013" + fmtH(R.wakeMed) + "</td></tr><tr><td class='tt-mut'>bedtime spread</td><td>\u00b1" + fmtH(R.bedStd) + "</td></tr><tr><td class='tt-mut'>wake spread</td><td>\u00b1" + fmtH(R.wakeStd) + "</td></tr></table>");
  attachTip(arc(R.idealBed, R.wakeMed, Rr - 22, GOOD, 0.95), "<span class='tt-h'>aligned window</span><table><tr><td class='tt-mut'>keep wake, bank</td><td>" + R.bestDurMed.toFixed(1) + " h</td></tr><tr><td class='tt-mut'>suggested bedtime</td><td>" + fmtH(R.idealBed) + "\u2013" + fmtH(R.idealBed + 0.5) + "</td></tr></table>");
  const T = (y, txt, col, size2) => { const t = el("text", { x: cx, y, "text-anchor": "middle", "font-size": size2, fill: col }, s); t.textContent = txt; };
  T(cy - 8, "actual", fg(), 15);
  T(cy + 12, "outer = you · inner = aligned", mut(), 11);
  T(cy + 34, "outer: " + fmtH(R.bedMed) + "–" + fmtH(R.wakeMed), BLUE, 11);
  T(cy + 50, "inner: " + fmtH(R.idealBed) + "–" + fmtH(R.wakeMed), GOOD, 11);
}

function clockText(R) {
  const label = R.midMed < 2.75 ? "early-morning" : R.midMed < 3.5 ? "morning" : R.midMed < 4.25 ? "late-morning" : R.midMed < 5 ? "early-evening" : R.midMed < 5.75 ? "evening" : "late-evening";
  $("sl-clocktext").innerHTML =
    `<div class="sl-callout"><b>Your circadian midpoint: ${fmtH(R.midMed)}</b><br>` +
    `Your sleep is centered in the ${R.midMed > 5 ? "morning" : "small hours"} — on the chronotype scale ` +
    `(early-morning → late-evening) that classifies you as <b>${label} type</b>. ` +
    `Stable or erratic? Wake-time spread is ${fmtH(R.wakeStd)} SD, bedtime spread ${fmtH(R.bedStd)} SD — the tighter number is your anchor.</div>` +
    `<div class="sl-note">Outer ring = actual median window (${fmtH(R.bedMed)} → ${fmtH(R.wakeMed)}). Inner ring = the aligned window that keeps ` +
    `your wake time and banks ${R.bestDurMed.toFixed(1)} h — the duration your best-scored nights actually got.</div>`;
}

function chartDow(R) {
  const host = $("sl-dow"); host.textContent = "";
  const W = 900, H = 220, x0 = 34, x1 = W - 10, y0 = 10, y1 = H - 40, maxv = 9.5;
  const s = el("svg", { viewBox: `0 0 ${W} ${H}`, role: "img", "aria-label": "Sleep by weekday" }, host);
  const Y = (v) => y0 + (y1 - y0) * (1 - v / maxv);
  grid(s, x0, x1, y0, y1, [2 / maxv, 4 / maxv, 6 / maxv, 8 / maxv], ["2", "4", "6", "8"]);
  const names = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"], order = [6, 0, 1, 2, 3, 4, 5], bw = (x1 - x0) / 7;
  order.forEach((d, i) => {
    const e = R.dows.find((x) => x.d === d); if (!e) return;
    const bar = el("rect", { x: x0 + i * bw + bw * 0.2, y: Y(e.dur), width: bw * 0.6, height: Y(0) - Y(e.dur), fill: acc(), opacity: 0.9 }, s);
    const t = el("text", { x: x0 + i * bw + bw / 2, y: Y(e.dur) - 4, "text-anchor": "middle", "font-size": 11, fill: fg() }, s); t.textContent = e.dur.toFixed(1) + "h";
    const t2 = el("text", { x: x0 + i * bw + bw / 2, y: H - 24, "text-anchor": "middle", "font-size": 11, fill: mut() }, s); t2.textContent = names[d] + " (" + e.n + ")";
    const t3 = el("text", { x: x0 + i * bw + bw / 2, y: H - 10, "text-anchor": "middle", "font-size": 10, fill: mut() }, s); t3.textContent = "bed " + fmtH(e.bed);
    attachTip(bar, "<span class='tt-h'>" + names[d] + "</span><table><tr><td class='tt-mut'>nights</td><td>" + e.n + "</td></tr><tr><td class='tt-mut'>median sleep</td><td>" + hhmm(e.dur) + "</td></tr><tr><td class='tt-mut'>median bedtime</td><td>" + fmtH(e.bed) + "</td></tr></table>");
  });
}

function chartDose(R) {
  const host = $("sl-dose"); host.textContent = "";
  const W = 900, H = 240, x0 = 40, x1 = W - 10, y0 = 14, y1 = H - 34;
  const s = el("svg", { viewBox: `0 0 ${W} ${H}`, role: "img", "aria-label": "Sleep length versus sleep score" }, host);
  const X = (v) => x0 + (x1 - x0) * (v - 4) / 5, Y = (v) => y0 + (y1 - y0) * (1 - (v - 40) / 60);
  [40, 60, 80, 100].forEach((v) => {
    const y = Y(v);
    el("line", { x1: x0, x2: x1, y1: y, y2: y, stroke: bd() }, s);
    const t = el("text", { x: x0 - 6, y: y + 4, "text-anchor": "end", "font-size": 11, fill: mut() }, s); t.textContent = v;
  });
  for (let h = 4; h <= 9; h++) { const t = el("text", { x: X(h), y: H - 12, "text-anchor": "middle", "font-size": 11, fill: mut() }, s); t.textContent = h + "h"; }
  if (R.bins.length >= 2) el("path", { d: R.bins.map((p, i) => (i ? "L" : "M") + X(p.x) + "," + Y(p.score)).join(""), fill: "none", stroke: acc(), "stroke-width": 2.5 }, s);
  R.bins.forEach((p) => {
    el("circle", { cx: X(p.x), cy: Y(p.score), r: 5, fill: acc() }, s);
    const hit = el("circle", { cx: X(p.x), cy: Y(p.score), r: 16, fill: "transparent" }, s);
    attachTip(hit, "<span class='tt-h'>" + p.lo + "\u2013" + p.hi + " h of sleep</span><table><tr><td class='tt-mut'>nights</td><td>" + p.n + "</td></tr><tr><td class='tt-mut'>mean score</td><td>" + Math.round(p.score) + "</td></tr></table>");
    const t = el("text", { x: X(p.x), y: Y(p.score) - 12, "text-anchor": "middle", "font-size": 11, fill: fg() }, s); t.textContent = Math.round(p.score) + " (n=" + p.n + ")";
  });
  $("sl-dose-note").textContent =
    `Night score vs. sleep length (r = ${R.rDurScore.toFixed(2)}). Your scores plateau around ${R.bestDurMed.toFixed(1)} h — that is the data-driven definition of your personal sleep need, and the basis for the suggested bedtime. ` +
    `If this chart correlates with something else you track here (activity load, symptoms), that is confounding, not noise: the longest sleeps are often consequences of illness, not causes of wellbeing.`;
}

// ---------- tiles ----------
function tiles(R) {
  const uniq = R.dates.length;
  const win = Math.round((Date.parse(R.last) - Date.parse(R.first)) / DAY) + 1;
  const unworn = win - uniq;
  const T = [
    ["Nights analyzed", String(R.sessions), `${uniq} distinct calendar start-dates — a couple of dates contain two sleep periods (a morning sleep plus a late bedtime the same day) · window ${R.first} → ${R.last} · ${unworn} unworn`],
    ["Median sleep", fmtH(R.durMed).slice(0, 2) + " h " + fmtH(R.durMed).slice(3) + " m", `only ${R.pctGe7}% of nights reach 7 h · ${R.pctLt6}% under 6 h`],
    ["Sleep onset", fmtH(R.bedMed), `10–90% ${fmtH(R.bedP10)}–${fmtH(R.bedP90)} · spread ±${fmtH(R.bedStd)}`],
    ["Wake time", fmtH(R.wakeMed), `10–90% ${fmtH(R.wakeP10)}–${fmtH(R.wakeP90)} · your stable anchor`],
    ["Suggested bedtime", fmtH(R.idealBed) + "–" + fmtH(R.idealBed + 0.5), `wake − ${R.bestDurMed.toFixed(1)} h (your best-scored nights) per the Oura ideal-bedtime rule`],
  ];
  $("sl-tiles").innerHTML = T.map(([tl, tv, ts]) =>
    `<div class="sl-tile"><div class="sl-tv">${tv}</div><div class="sl-tl">${tl}</div><div class="sl-ts">${ts}</div></div>`).join("");
  $("sl-window").textContent = `${R.sessions} sessions · ${R.first} → ${R.last}`;
}

// debug/test hook
window.__SL = { buildSessions, analyze, fmtH };

// ---------- boot ----------
async function loadRings() {
  const r = await (await fetch("/api/rings", { headers: { "x-oura-dash": "1" } })).json();
  const sel = $("sleep-ring-sel");
  const saved = localStorage.getItem("sleep-ring") || "";
  sel.innerHTML = (r || []).map((x) => `<option value="${x.serial}">${x.name || x.serial}</option>`).join("");
  if (saved && r.some((x) => x.serial === saved)) sel.value = saved;
  return r;
}

async function run(rings) {
  const serial = $("sleep-ring-sel").value || (rings[0] || {}).serial;
  if (!serial) { $("sl-lede").textContent = "No ring is registered yet."; return; }
  const sm = await (await fetch(`/api/summary?tz=${-new Date().getTimezoneOffset() / 60}&serial=${encodeURIComponent(serial)}`, { headers: { "x-oura-dash": "1" } })).json();
  if (!sm || sm.error) { $("sl-lede").textContent = "No staged sleep data for this ring yet: " + ((sm && sm.error) || ""); return; }
  const ss = buildSessions(sm.nights || []);
  if (!ss.length) { $("sl-lede").textContent = "No analyzable nights for this ring yet."; return; }
  const R = analyze(ss);
  tiles(R); chartTiming(ss); chartDur(ss, R.roll); chartClock(R); clockText(R); chartDow(R); chartDose(R);
}

(async () => {
  TZ = -new Date().getTimezoneOffset() / 60;
  const rings = await loadRings();
  $("sleep-ring-sel").addEventListener("change", (e) => { localStorage.setItem("sleep-ring", e.target.value); run(rings); });
  run(rings);
})();
})();
