/* Cytoneme Dynamics Analyzer - figure builders.
 * Every builder returns a Plotly figure { data, layout, name } so the same
 * figure can be drawn on screen and exported as PNG/SVG. */
(function (root) {
  'use strict';
  const CA = root.CA || (root.CA = {});

  const VIRIDIS = ['#440154', '#3b528b', '#21918c', '#5ec962', '#fde725'];
  function lerpHex(a, b, t) {
    const p = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16));
    const A = p(a), B = p(b); return '#' + A.map((v, i) => Math.round(v + (B[i] - v) * t).toString(16).padStart(2, '0')).join('');
  }
  function viridisAt(t) { const s = t * (VIRIDIS.length - 1); const i = Math.min(VIRIDIS.length - 2, Math.floor(s)); return lerpHex(VIRIDIS[i], VIRIDIS[i + 1], s - i); }
  // ---- graph style options (user adjustable) ----
  const STYLE_DEFAULTS = {
    palette: 'default', custom: {},
    pointSize: 7, pointOpacity: 0.85, pointOutline: true, jitter: 0.38,
    showViolin: true, showBox: true, showPoints: true, showMeans: true, violinOpacity: 0.35,
    lineWidth: 2, traceOpacity: 0.25, showFit: true,
    fontFamily: 'Public Sans', fontSize: 13, showTitle: true, showGrid: true, axisLines: true,
    background: 'page', heatScale: 'viridis', status: {},
    exportWidth: 900, exportHeight: 700, exportScale: 3, exportFormat: 'png',
  };
  const PALETTES = {
    default: null, // page palette (validated for colour-vision deficiency)
    okabe: ['#E69F00', '#56B4E9', '#009E73', '#F0E442', '#0072B2', '#D55E00', '#CC79A7', '#000000'],
    tableau: ['#4E79A7', '#F28E2B', '#E15759', '#76B7B2', '#59A14F', '#EDC948', '#B07AA1', '#FF9DA7'],
    pastel: ['#8DD3C7', '#FDB462', '#BEBADA', '#FB8072', '#80B1D3', '#B3DE69', '#FCCDE5', '#D9D9D9'],
    viridis: 'ramp', greys: 'ramp',
  };
  const SCALES = {
    viridis: VIRIDIS,
    cividis: ['#00224e', '#35456c', '#666970', '#948e77', '#c8b866', '#fee838'],
    magma: ['#000004', '#3b0f70', '#8c2981', '#de4968', '#fe9f6d', '#fcfdbf'],
    plasma: ['#0d0887', '#6a00a8', '#b12a90', '#e16462', '#fca636', '#f0f921'],
    inferno: ['#000004', '#420a68', '#932667', '#dd513a', '#fca50a', '#fcffa4'],
    paper: ['#800080', '#ffff00'],
    greys: ['#f2f2f2', '#1a1a1a'],
    blues: ['#eff3ff', '#6baed6', '#08306b'],
  };
  const FONTS = { 'Public Sans': '"Public Sans", system-ui, sans-serif', Arial: 'Arial, Helvetica, sans-serif', Helvetica: 'Helvetica, Arial, sans-serif', 'Times New Roman': '"Times New Roman", Times, serif', Georgia: 'Georgia, serif', 'Courier New': '"Courier New", monospace' };
  const SYMBOLS = ['circle', 'square', 'diamond', 'triangle-up', 'triangle-down', 'cross', 'x', 'star', 'hexagon', 'pentagon'];
  const fmt = (v, d = 3) => (v === null || v === undefined || !Number.isFinite(v) ? 'NA' : Math.abs(v) >= 1000 || (Math.abs(v) < 0.01 && v !== 0) ? v.toExponential(2) : (+v.toPrecision(d + 1)).toString());

  /** Context passed to every builder. */
  function makeCtx(T, res, ui) {
    const groups = ui.groupOrder.filter(g => res.cytonemes.some(c => c.Genotype === g));
    const sgroups = ui.groupOrder.filter(g => res.structures.some(s => s.Group === g));
    const st = Object.assign({}, STYLE_DEFAULTS, ui.style || {});
    const color = g => {
      if (st.custom && st.custom[g]) return st.custom[g];
      const i = ui.groupOrder.indexOf(g); const n = ui.groupOrder.length; const t = n < 2 ? 0 : i / (n - 1);
      if (st.palette === 'viridis') return viridisAt(t * 0.9);
      if (st.palette === 'greys') return lerpHex('#1f1f1f', '#b0b0b0', t);
      const pal = PALETTES[st.palette] || T.series;
      return pal[i % pal.length];
    };
    const sc = k => (st.status && st.status[k]) || T[k];
    const stops = SCALES[st.heatScale] || VIRIDIS;
    const scale = () => stops.map((c, i) => [i / (stops.length - 1), c]);
    const u = ui.units;
    const unitText = code => ({ L: u.length, T: u.time, V: `${u.length}/${u.time}`, '1/T': `1/${u.time}`, '%': '%', deg: '°', '': '' }[code] ?? '');
    const pinfo = key => [...CA.PARAMS, ...CA.EXTRA, ...CA.STATIC_PARAMS].find(p => p.key === key) || { key, label: key, unit: '' };
    const axisTitle = key => { const p = pinfo(key); const ut = unitText(p.unit); return ut ? `${p.label} (${ut})` : p.label; };
    return { T, res, ui, st, groups, sgroups, color, sc, scale, unitText, pinfo, axisTitle };
  }

  function baseLayout(ctx, extra) {
    const T = ctx.T, st = ctx.st;
    const ax = () => ({ gridcolor: T.grid, zerolinecolor: T.grid, linecolor: T.axis, tickcolor: T.axis, ticks: 'outside', ticklen: 4, automargin: true, title: { standoff: 8 }, showline: st.axisLines, showgrid: st.showGrid });
    const bg = st.background === 'transparent' ? 'rgba(0,0,0,0)' : T.bg;
    const family = FONTS[st.fontFamily] || T.font;
    const l = {
      font: { family, size: st.fontSize, color: T.ink },
      paper_bgcolor: bg, plot_bgcolor: bg,
      margin: { l: 64, r: 20, t: 84, b: 56 },
      xaxis: ax(), yaxis: ax(),
      legend: { orientation: 'h', y: 1.02, yanchor: 'bottom', x: 0, bgcolor: 'rgba(0,0,0,0)' },
      hoverlabel: { bgcolor: T.bg, bordercolor: T.axis, font: { color: T.ink, family } },
      title: { x: 0, xanchor: 'left', xref: 'container', y: 1, yref: 'container', yanchor: 'top', pad: { t: 14, l: 6 }, font: { size: st.fontSize + 2 } },
    };
    const out = deepMerge(l, extra || {});
    if (!st.showGrid) { for (const k in out) if (/^[xy]axis\d*$/.test(k)) out[k].showgrid = false; if (out.polar) { out.polar.angularaxis.showgrid = false; out.polar.radialaxis.showgrid = false; } }
    if (!st.showTitle) { out.title = Object.assign({}, out.title, { text: '' }); out.margin = Object.assign({}, out.margin, { t: Math.min(out.margin.t, out.showlegend === false ? 20 : 44) }); }
    return out;
  }
  function deepMerge(a, b) {
    for (const k in b) {
      if (b[k] && typeof b[k] === 'object' && !Array.isArray(b[k]) && a[k] && typeof a[k] === 'object') deepMerge(a[k], b[k]);
      else a[k] = b[k];
    }
    return a;
  }
  // deterministic jitter so exports match the screen
  function jitter(i, w) { let s = (i + 1) * 16807 % 2147483647; s = s * 16807 % 2147483647; return ((s / 2147483647) - 0.5) * w; }

  // ---- group comparison -----------------------------------------------------
  function violinFig(ctx, key, opts = {}) {
    const rows = opts.static ? ctx.res.structures : ctx.res.cytonemes;
    const gk = opts.static ? 'Group' : 'Genotype';
    const data = []; const groups = opts.static ? ctx.sgroups : ctx.groups;
    groups.forEach((g, gi) => {
      const rs = rows.filter(r => r[gk] === g && Number.isFinite(r[key]));
      if (!rs.length) return;
      const col = ctx.color(g);
      // Plotly's violin kernel density hangs on zero spread; draw only points then
      const spread = new Set(rs.map(r => +r[key].toPrecision(10))).size >= 2;
      const st = ctx.st;
      if (spread && (st.showViolin || st.showBox)) data.push({
        type: 'violin', x: rs.map(() => g), y: rs.map(r => r[key]), name: g, legendgroup: g, showlegend: false,
        line: { color: st.showViolin ? col : 'rgba(0,0,0,0)', width: 1.5 }, fillcolor: st.showViolin ? col : 'rgba(0,0,0,0)', opacity: st.showViolin ? st.violinOpacity : 1, points: false, spanmode: 'hard',
        box: { visible: st.showBox && opts.box !== false, width: st.showViolin ? 0.12 : 0.3, fillcolor: st.showViolin ? ctx.T.bg : col, line: { color: ctx.T.ink, width: 1 } },
        meanline: { visible: false }, hoverinfo: 'skip', scalemode: 'width', width: 0.8,
      });
      // points, one marker shape per sample (SuperPlot style)
      const samples = [...new Set(rs.map(r => r.Sample))];
      samples.forEach((s, si) => {
        const ps = rs.filter(r => r.Sample === s);
        if (st.showPoints || !spread) data.push({
          type: 'scatter', mode: 'markers', x: ps.map((_, i) => gi + jitter(i + si * 97, st.jitter)), y: ps.map(r => r[key]),
          name: `${g} · sample ${s}`, legendgroup: g, showlegend: false, xaxis: 'x2',
          marker: { color: col, size: st.pointSize, symbol: SYMBOLS[si % SYMBOLS.length], opacity: st.pointOpacity, line: { color: ctx.T.bg, width: st.pointOutline ? 1 : 0 } },
          customdata: ps.map(r => [r.CytonemeID ?? '', s]),
          hovertemplate: `<b>${esc(g)}</b><br>sample %{customdata[1]} · ID %{customdata[0]}<br>%{y:.4g}<extra></extra>`,
        });
        if (st.showMeans && (opts.sampleMeans !== false && samples.length > 1 || opts.sampleMeans === true)) {
          const m = CA.describe(ps.map(r => r[key])).mean;
          data.push({
            type: 'scatter', mode: 'markers', x: [gi + jitter(si * 13, 0.3)], y: [m], xaxis: 'x2', showlegend: false,
            marker: { color: col, size: Math.max(10, st.pointSize * 2), symbol: SYMBOLS[si % SYMBOLS.length], line: { color: ctx.T.ink, width: 1.5 } },
            hovertemplate: `<b>${esc(g)}</b><br>sample ${esc(s)} mean (n=${ps.length})<br>%{y:.4g}<extra></extra>`,
          });
        }
      });
    });
    const n = groups.length;
    return {
      name: `${key}_by_group`,
      data,
      layout: baseLayout(ctx, {
        title: { text: opts.title ?? ctx.pinfo(key).label },
        xaxis: { type: 'category', categoryorder: 'array', categoryarray: groups, range: [-0.5, n - 0.5], showgrid: false, title: { text: '' } },
        xaxis2: { overlaying: 'x', range: [-0.5, n - 0.5], visible: false },
        yaxis: { title: { text: ctx.axisTitle(key) }, zeroline: false },
        violingap: 0.2, margin: opts.compact ? { l: 56, r: 10, t: 40, b: 36 } : { t: 52 },
      }),
    };
  }

  // ---- relationships --------------------------------------------------------
  function scatterFig(ctx, xKey, yKey, opts = {}) {
    const data = [];
    ctx.groups.forEach(g => {
      const rs = ctx.res.cytonemes.filter(r => r.Genotype === g && Number.isFinite(r[xKey]) && Number.isFinite(r[yKey]));
      if (!rs.length) return;
      const col = ctx.color(g);
      data.push({
        type: 'scatter', mode: 'markers', name: g, legendgroup: g, x: rs.map(r => r[xKey]), y: rs.map(r => r[yKey]),
        marker: { color: col, size: ctx.st.pointSize + 2, opacity: ctx.st.pointOpacity, line: { color: ctx.T.bg, width: ctx.st.pointOutline ? 1.5 : 0 } },
        customdata: rs.map(r => [r.CytonemeID, r.Sample]),
        hovertemplate: `<b>${esc(g)}</b> · sample %{customdata[1]} · ID %{customdata[0]}<br>x %{x:.4g}<br>y %{y:.4g}<extra></extra>`,
      });
      if (opts.fit !== false && ctx.st.showFit) {
        const f = CA.loess(rs.map(r => r[xKey]), rs.map(r => r[yKey]));
        if (f) data.push({ type: 'scatter', mode: 'lines', x: f.x, y: f.y, legendgroup: g, showlegend: false, line: { color: col, width: ctx.st.lineWidth, dash: 'dash' }, hoverinfo: 'skip' });
      }
    });
    return {
      name: `${yKey}_vs_${xKey}`, data,
      layout: baseLayout(ctx, { title: { text: `${ctx.pinfo(yKey).label} vs ${ctx.pinfo(xKey).label.toLowerCase()}` }, xaxis: { title: { text: ctx.axisTitle(xKey) } }, yaxis: { title: { text: ctx.axisTitle(yKey) } } }),
    };
  }

  function corrFig(ctx, rows, keys, title, method, use) {
    const { M, N, nComplete } = CA.corMatrix(rows, keys, method, use);
    const labels = keys.map(k => ctx.pinfo(k).label);
    const z = M.map((r, i) => r.map((v, j) => (j <= i ? v : null)));
    const text = z.map((r, i) => r.map((v, j) => (v === null ? '' : v.toFixed(2))));
    const hover = M.map((r, i) => r.map((v, j) => `${labels[i]} × ${labels[j]}<br>r = ${v === null ? 'NA' : v.toFixed(3)}<br>n = ${N[i][j]}`));
    const T = ctx.T;
    return {
      name: `correlation_${title.replace(/\W+/g, '_')}`,
      data: [{
        type: 'heatmap', z, x: labels, y: labels, text, texttemplate: keys.length <= 16 ? '%{text}' : '', textfont: { size: 10 },
        hovertext: hover, hoverinfo: 'text', zmin: -1, zmax: 1, xgap: 2, ygap: 2,
        colorscale: [[0, T.neg], [0.5, T.mid], [1, T.pos]], colorbar: { title: { text: method === 'spearman' ? 'ρ' : 'r', side: 'right' }, thickness: 12, len: 0.6 },
      }],
      layout: baseLayout(ctx, {
        title: { text: `${title} · ${method === 'spearman' ? 'Spearman' : 'Pearson'}${use === 'complete' ? `, complete cases (n=${nComplete})` : ', pairwise'}` },
        xaxis: { tickangle: -45, showgrid: false, ticks: '' }, yaxis: { autorange: 'reversed', showgrid: false, ticks: '' },
        margin: { l: 150, b: 150, t: 52, r: 20 },
      }),
    };
  }

  // ---- dynamics -------------------------------------------------------------
  function orderedCyts(ctx, g) {
    const cs = ctx.res.cytonemes.filter(c => c.Genotype === g);
    const maxN = Math.max(0, ...cs.map(c => c.series.length));
    const vecs = cs.map(c => Array.from({ length: maxN }, (_, i) => (c.series[i] ? c.series[i].length : 0)));
    return CA.hclustOrder(vecs).map(i => cs[i]);
  }

  // Time range over all time-lapse groups of the experiment, so per-group heatmaps share one x axis.
  function sharedTimeRange(ctx, tk) {
    const key = '_range_' + tk;
    if (ctx[key]) return ctx[key];
    let min = Infinity, max = -Infinity;
    ctx.res.cytonemes.filter(c => ctx.groups.includes(c.Genotype)).forEach(c => c.series.forEach(s => {
      if (s[tk] < min) min = s[tk]; if (s[tk] > max) max = s[tk];
    }));
    if (!isFinite(min)) { min = 0; max = 1; }
    const dts = ctx.res.perSample.filter(p => ctx.groups.includes(p.group) && p.frameInterval).map(p => p.frameInterval);
    const pad = (dts.length ? Math.max(...dts) : 1) / 2;
    return (ctx[key] = { min, max, pad });
  }

  function heatFig(ctx, g, kind, axis) {
    const cs = orderedCyts(ctx, g);
    const T = ctx.T; const tk = axis === 'abs' ? 'time' : 'rel';
    const dt = Math.min(...ctx.res.perSample.filter(p => p.group === g && p.frameInterval).map(p => p.frameInterval)) || 1;
    // one regular column per frame interval, spanning the time range shared by every group
    const R = sharedTimeRange(ctx, tk);
    const c0 = Math.round(R.min / dt), c1 = Math.round(R.max / dt);
    const cols = Array.from({ length: Math.max(1, c1 - c0 + 1) }, (_, i) => c0 + i); const colIdx = new Map(cols.map((v, i) => [v, i]));
    const z = cs.map(() => cols.map(() => null)); const hv = cs.map(() => cols.map(() => ''));
    const STATUS = { FWD: 0, STALL: 1, REV: 2 };
    cs.forEach((c, r) => c.series.forEach(s => {
      const j = colIdx.get(Math.round(s[tk] / dt)); if (j === undefined) return;
      const v = kind === 'length' ? s.length : kind === 'step' ? s.step : (s.status ? STATUS[s.status] : null);
      z[r][j] = v;
      hv[r][j] = `ID ${c.CytonemeID} · sample ${c.Sample}<br>t ${fmt(s[tk])} ${ctx.ui.units.time}<br>length ${fmt(s.length)}<br>step ${fmt(s.step)}<br>${s.status || 'start'}`;
    }));
    let trace;
    const x = cols.map(v => v * dt);
    if (kind === 'length') {
      const zmax = Math.max(...ctx.res.cytonemes.map(c => c.Max_length)); // same scale for every group, as in R
      trace = { colorscale: ctx.scale(), zmin: 0, zmax, colorbar: { title: { text: ctx.axisTitle('Max_length').replace('Maximum length', 'Length') }, thickness: 12 } };
    } else if (kind === 'step') {
      const m = Math.max(...ctx.res.cytonemes.flatMap(c => c.series.map(s => Math.abs(s.step)))) || 1;
      trace = { colorscale: [[0, T.neg], [0.5, T.mid], [1, T.pos]], zmin: -m, zmax: m, colorbar: { title: { text: `Step (${ctx.ui.units.length})` }, thickness: 12 } };
    } else {
      const F = ctx.sc('fwd'), S = ctx.sc('stall'), Rv = ctx.sc('rev');
      trace = { colorscale: [[0, F], [0.333, F], [0.334, S], [0.666, S], [0.667, Rv], [1, Rv]], zmin: -0.5, zmax: 2.5,
        colorbar: { tickvals: [0, 1, 2], ticktext: ['FWD', 'STALL', 'REV'], thickness: 12, title: { text: 'Motion' } } };
    }
    const title = { length: 'Length change by cytoneme over time', step: 'Step length by cytoneme over time', status: 'Motion status by cytoneme over time' }[kind];
    return {
      name: `${kind}_heatmap_${axis === 'abs' ? 'time' : 'relative_time'}_${g}`,
      data: [Object.assign({ type: 'heatmap', z, x, y: cs.map((c, i) => i), hovertext: hv, hoverinfo: 'text', xgap: 0, ygap: cs.length < 60 ? 1 : 0 }, trace)],
      layout: baseLayout(ctx, {
        title: { text: `${title} · ${g}` }, margin: { t: 52 }, height: Math.max(320, Math.min(900, 120 + cs.length * 9)),
        xaxis: { title: { text: `${axis === 'abs' ? 'Time' : 'Time since first trace'} (${ctx.ui.units.time})` }, showgrid: false, range: [R.min - R.pad, R.max + R.pad], autorange: false },
        yaxis: { title: { text: `Cytonemes (n=${cs.length}, clustered)` }, showticklabels: false, showgrid: false, ticks: '', autorange: 'reversed' },
      }),
    };
  }

  function trajFig(ctx, align) {
    const data = [];
    ctx.groups.forEach(g => {
      const cs = ctx.res.cytonemes.filter(c => c.Genotype === g); if (!cs.length) return;
      const col = ctx.color(g);
      const bins = new Map();
      cs.forEach((c, k) => {
        const t0 = align === 'peak' ? c.Time_to_max : 0;
        const xs = c.series.map(s => s.rel - t0), ys = c.series.map(s => s.length);
        data.push({ type: 'scatter', mode: 'lines', x: xs, y: ys, legendgroup: g, showlegend: false, line: { color: col, width: Math.max(0.5, ctx.st.lineWidth / 2) }, opacity: ctx.st.traceOpacity, hoverinfo: 'skip' });
        const dt = ctx.res.perSample.find(p => p.file === c.File)?.frameInterval || 1;
        xs.forEach((x, i) => { const b = Math.round(x / dt) * dt; const key = +b.toFixed(6); if (!bins.has(key)) bins.set(key, []); bins.get(key).push(ys[i]); });
      });
      const keys = [...bins.keys()].sort((a, b) => a - b).filter(k => bins.get(k).length >= Math.max(3, cs.length * 0.2));
      const st = keys.map(k => CA.describe(bins.get(k)));
      const lo = st.map(s => s.mean - 1.96 * (s.sem || 0)), hi = st.map(s => s.mean + 1.96 * (s.sem || 0));
      data.push({ type: 'scatter', mode: 'lines', x: keys.concat(keys.slice().reverse()), y: hi.concat(lo.reverse()), fill: 'toself', fillcolor: col, opacity: Math.min(0.5, ctx.st.violinOpacity * 0.6), line: { width: 0 }, legendgroup: g, showlegend: false, hoverinfo: 'skip' });
      data.push({ type: 'scatter', mode: 'lines', name: `${g} mean ± 95% CI`, x: keys, y: st.map(s => s.mean), legendgroup: g, line: { color: col, width: ctx.st.lineWidth + 1 },
        customdata: st.map(s => s.n), hovertemplate: `<b>${esc(g)}</b><br>t %{x:.3g}<br>mean %{y:.3g} (n=%{customdata})<extra></extra>` });
    });
    return {
      name: `length_trajectories_${align}`, data,
      layout: baseLayout(ctx, {
        title: { text: align === 'peak' ? 'Length aligned to maximum length' : 'Length since first trace' },
        xaxis: { title: { text: `${align === 'peak' ? 'Time relative to max length' : 'Time since first trace'} (${ctx.ui.units.time})` }, zeroline: align === 'peak' },
        yaxis: { title: { text: `Length (${ctx.ui.units.length})` }, rangemode: 'tozero' },
      }),
    };
  }

  function stateBudgetFig(ctx) {
    const states = [['Frac_FWD', 'Extending', ctx.sc('fwd')], ['Frac_STALL', 'Stalled', ctx.sc('stall')], ['Frac_REV', 'Retracting', ctx.sc('rev')]];
    const data = states.map(([k, label, col]) => ({
      type: 'bar', orientation: 'h', name: label, y: ctx.groups,
      x: ctx.groups.map(g => CA.describe(ctx.res.cytonemes.filter(c => c.Genotype === g).map(c => c[k])).mean),
      marker: { color: col, line: { color: ctx.T.bg, width: 2 } }, hovertemplate: `${label}: %{x:.1f}%<extra>%{y}</extra>`,
      texttemplate: '%{x:.0f}%', textposition: 'inside', insidetextanchor: 'middle',
    }));
    return { name: 'motion_time_budget', data, layout: baseLayout(ctx, { title: { text: 'Share of lifetime in each motion state' }, barmode: 'stack', height: 190 + 46 * ctx.groups.length, xaxis: { range: [0, 100], title: { text: '% of lifetime' } }, yaxis: { autorange: 'reversed', type: 'category', showgrid: false } }) };
  }

  function transitionFig(ctx, g) {
    const S = ['FWD', 'STALL', 'REV']; const C = S.map(() => S.map(() => 0));
    ctx.res.cytonemes.filter(c => c.Genotype === g).forEach(c => {
      const st = c.series.map(s => s.status).filter(Boolean);
      for (let i = 1; i < st.length; i++) C[S.indexOf(st[i - 1])][S.indexOf(st[i])]++;
    });
    const P = C.map(r => { const t = r.reduce((a, b) => a + b, 0); return r.map(v => (t ? v / t : null)); });
    return {
      name: `transitions_${g}`,
      data: [{ type: 'heatmap', z: P, x: S, y: S, zmin: 0, zmax: 1, xgap: 3, ygap: 3, text: P.map((r, i) => r.map((v, j) => (v === null ? '' : `${(v * 100).toFixed(0)}%<br>n=${C[i][j]}`))), texttemplate: '%{text}', textfont: { size: 13 },
        colorscale: [[0, ctx.T.mid], [1, ctx.T.pos]], showscale: false, hovertemplate: 'from %{y} to %{x}: %{z:.2f}<extra></extra>' }],
      layout: baseLayout(ctx, { title: { text: `Next-step probability · ${g}` }, height: 340, xaxis: { title: { text: 'next step' }, side: 'bottom', showgrid: false }, yaxis: { title: { text: 'current step' }, autorange: 'reversed', showgrid: false }, margin: { l: 80, r: 10, t: 52, b: 56 } }),
    };
  }

  function activityFig(ctx) {
    const data = [];
    ctx.groups.forEach(g => {
      const samples = ctx.res.perSample.filter(p => p.group === g && p.mode === 'dynamic');
      samples.forEach((p, si) => {
        const cs = ctx.res.cytonemes.filter(c => c.File === p.file);
        const tset = [...new Set(cs.flatMap(c => c.series.map(s => s.time)))].sort((a, b) => a - b);
        const counts = tset.map(t => cs.filter(c => c.series.some(s => s.time === t && s.length > 0)).length);
        data.push({ type: 'scatter', mode: 'lines', line: { color: ctx.color(g), width: ctx.st.lineWidth, shape: 'hv', dash: ['solid', 'dot', 'dash', 'longdash', 'dashdot'][si % 5] },
          name: `${g} · ${p.sample}`, legendgroup: g, x: tset, y: counts, hovertemplate: `${esc(g)} · sample ${esc(p.sample)}<br>t %{x:.3g}: %{y} measured cytonemes present<extra></extra>` });
      });
    });
    return { name: 'cytonemes_present_over_time', data, layout: baseLayout(ctx, { title: { text: 'Measured cytonemes present (length > 0) at each time point' }, xaxis: { title: { text: `Time (${ctx.ui.units.time})` } }, yaxis: { title: { text: 'Cytonemes' }, rangemode: 'tozero' } }) };
  }

  function survivalFig(ctx) {
    const data = [];
    ctx.groups.forEach(g => {
      const cs = ctx.res.cytonemes.filter(c => c.Genotype === g && Number.isFinite(c.Lifetime)); if (!cs.length) return;
      const obs = cs.map(c => ({ t: c.Lifetime, event: c.Censored === 'no' })).sort((a, b) => a.t - b.t);
      let atRisk = obs.length, S = 1; const xs = [0], ys = [1], cx = [], cy = [];
      const times = [...new Set(obs.map(o => o.t))];
      for (const t of times) {
        const here = obs.filter(o => o.t === t); const d = here.filter(o => o.event).length;
        if (d) { xs.push(t, t); ys.push(S, S * (1 - d / atRisk)); S *= 1 - d / atRisk; }
        here.filter(o => !o.event).forEach(() => { cx.push(t); cy.push(S); });
        atRisk -= here.length;
      }
      xs.push(Math.max(...obs.map(o => o.t))); ys.push(S);
      const col = ctx.color(g);
      data.push({ type: 'scatter', mode: 'lines', name: `${g} (n=${cs.length})`, legendgroup: g, x: xs, y: ys, line: { color: col, width: ctx.st.lineWidth + 0.5 }, hovertemplate: `${esc(g)}<br>%{x:.3g}: %{y:.2f} still present<extra></extra>` });
      if (cx.length) data.push({ type: 'scatter', mode: 'markers', legendgroup: g, showlegend: false, x: cx, y: cy, marker: { symbol: 'line-ns-open', size: 10, color: col, line: { width: 2 } }, hovertemplate: `${esc(g)}: censored at %{x:.3g}<extra></extra>` });
    });
    return { name: 'lifetime_survival', data, layout: baseLayout(ctx, { title: { text: 'Cytoneme persistence (Kaplan-Meier)' }, xaxis: { title: { text: `Lifetime (${ctx.ui.units.time})` }, rangemode: 'tozero' }, yaxis: { title: { text: 'Fraction still present' }, range: [0, 1.05] } }) };
  }

  // ---- direction & space ----------------------------------------------------
  function roseFig(ctx, rows, gk, key, title) {
    const data = []; const bw = 30;
    (gk === 'Group' ? ctx.sgroups : ctx.groups).forEach(g => {
      const a = rows.filter(r => r[gk] === g && Number.isFinite(r[key])).map(r => ((r[key] % 360) + 360) % 360);
      if (!a.length) return;
      const counts = Array.from({ length: 360 / bw }, (_, i) => a.filter(v => v >= i * bw && v < (i + 1) * bw).length / a.length * 100);
      data.push({ type: 'barpolar', name: `${g} (n=${a.length})`, r: counts, theta: counts.map((_, i) => i * bw + bw / 2), width: bw * 0.9,
        marker: { color: ctx.color(g), opacity: Math.min(1, ctx.st.violinOpacity + 0.2), line: { color: ctx.color(g), width: 1.5 } }, hovertemplate: `${esc(g)}<br>%{theta}°: %{r:.1f}%<extra></extra>` });
    });
    const T = ctx.T;
    return { name: `direction_rose_${key}`, data, layout: baseLayout(ctx, { title: { text: title }, polar: { bgcolor: ctx.st.background === 'transparent' ? 'rgba(0,0,0,0)' : T.bg, angularaxis: { direction: 'counterclockwise', rotation: 0, gridcolor: T.grid, linecolor: T.axis, color: T.ink }, radialaxis: { ticksuffix: '%', gridcolor: T.grid, linecolor: T.axis, color: T.muted, angle: 90 } }, barmode: 'overlay', margin: { l: 40, r: 40, t: 110, b: 40 }, legend: { y: 1.16 } }) };
  }

  function mapFig(ctx, file) {
    const cs = ctx.res.cytonemes.filter(c => c.File === file && c.tip.x != null && c.base.x != null);
    const zmax = Math.max(...cs.map(c => c.Max_length), 1);
    const T = ctx.T;
    const lines = { type: 'scatter', mode: 'lines', x: cs.flatMap(c => [c.base.x, c.tip.x, null]), y: cs.flatMap(c => [c.base.y, c.tip.y, null]), line: { color: T.muted, width: 1.5 }, hoverinfo: 'skip', showlegend: false };
    const bases = { type: 'scatter', mode: 'markers', name: 'base', x: cs.map(c => c.base.x), y: cs.map(c => c.base.y), marker: { size: 6, color: T.ink, symbol: 'circle-open' }, hovertemplate: 'base<extra></extra>' };
    const tips = { type: 'scatter', mode: 'markers', name: 'tip at max length', x: cs.map(c => c.tip.x), y: cs.map(c => c.tip.y),
      marker: { size: ctx.st.pointSize + 4, opacity: ctx.st.pointOpacity, color: cs.map(c => c.Max_length), cmin: 0, cmax: zmax, colorscale: ctx.scale(), line: { color: T.bg, width: ctx.st.pointOutline ? 1 : 0 }, colorbar: { title: { text: `Max length (${ctx.ui.units.length})` }, thickness: 12 } },
      customdata: cs.map(c => [c.CytonemeID, c.Max_length, c.Lifetime]), hovertemplate: 'ID %{customdata[0]}<br>max length %{customdata[1]:.3g}<br>lifetime %{customdata[2]:.3g}<extra></extra>' };
    const s = ctx.res.perSample.find(p => p.file === file);
    return { name: `map_${file.replace(/\W+/g, '_')}`, data: [lines, bases, tips], layout: baseLayout(ctx, { title: { text: `Bases and tips (at max length) · ${s.group} sample ${s.sample}` }, xaxis: { title: { text: 'x (pixels)' }, scaleanchor: 'y', zeroline: false }, yaxis: { title: { text: 'y (pixels)' }, autorange: 'reversed', zeroline: false } }) };
  }

  // ---- static images ----------------------------------------------------------
  function ecdfFig(ctx, rows, gk, key, title) {
    const data = ctx.sgroups.map(g => {
      const v = rows.filter(r => r[gk] === g && Number.isFinite(r[key])).map(r => r[key]).sort((a, b) => a - b);
      if (!v.length) return null;
      return { type: 'scatter', mode: 'lines', name: `${g} (n=${v.length})`, x: v, y: v.map((_, i) => (i + 1) / v.length), line: { shape: 'hv', color: ctx.color(g), width: ctx.st.lineWidth + 0.5 }, hovertemplate: `${esc(g)}<br>%{y:.0%} ≤ %{x:.3g}<extra></extra>` };
    }).filter(Boolean);
    return { name: `ecdf_${key}`, data, layout: baseLayout(ctx, { title: { text: title }, xaxis: { title: { text: ctx.axisTitle(key) } }, yaxis: { title: { text: 'Cumulative fraction' }, tickformat: '.0%', range: [0, 1.02] } }) };
  }

  function countFig(ctx) {
    const ps = ctx.res.perSample.filter(p => p.mode === 'static');
    return { name: 'structures_per_image', data: ctx.sgroups.map(g => { const q = ps.filter(p => p.group === g); return q.length ? { type: 'bar', name: g, x: q.map(p => `${g} · ${p.sample}`), y: q.map(p => p.n), marker: { color: ctx.color(g) }, hovertemplate: '%{x}: %{y}<extra></extra>' } : null; }).filter(Boolean),
      layout: baseLayout(ctx, { title: { text: 'Structures measured per image' }, yaxis: { title: { text: 'Count' } }, xaxis: { type: 'category', tickangle: -30 }, showlegend: false }) };
  }

  function esc(s) { return String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c])); }

  Object.assign(CA, { STYLE_DEFAULTS, PALETTES, SCALES, FONTS, makeCtx, violinFig, scatterFig, corrFig, heatFig, trajFig, stateBudgetFig, transitionFig, activityFig, survivalFig, roseFig, mapFig, ecdfFig, countFig, fmt, esc, viridisAt });
  if (typeof module !== 'undefined' && module.exports) module.exports = CA;
})(typeof window !== 'undefined' ? window : globalThis);
