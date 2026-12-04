/* Cytoneme Dynamics Analyzer - per-cytoneme parameters.
 * Port of Cytoneme_filipodia_dynamics_pipeline_ALLinONE.R (Barbosa & Kornberg 2022)
 * with two calculation modes:
 *   'original'  - reproduces the R script's numbers exactly
 *   'corrected' - fixes Lifetime / speed definitions and recovers ID collisions
 * Browser: window.CA. Node: module.exports. */
(function (root) {
  'use strict';
  const CA = root.CA || (root.CA = {});

  // ---- parameter catalogue -------------------------------------------------
  // unit codes: L length, T time, V length/time, '' none, '%' share, 'deg'
  const PARAMS = [
    { key: 'Average_stepsize', label: 'Average step size', unit: 'L', desc: 'Mean absolute length change between consecutive time points.' },
    { key: 'Ave_FWD_stepsize', label: 'Average forward step', unit: 'L', desc: 'Mean length gain of the steps classified as extension (FWD).' },
    { key: 'Ave_REV_stepsize', label: 'Average reverse step', unit: 'L', desc: 'Mean length change of retraction (REV) steps (negative).' },
    { key: 'Ave_STALL_stepsize', label: 'Average stall step', unit: 'L', desc: 'Mean absolute length change of steps classified as stalled.' },
    { key: 'Total_Displacement', label: 'Total displacement', unit: 'L', desc: 'Sum of absolute length changes travelled by the tip.' },
    { key: 'Displa_FWD', label: 'Forward displacement', unit: 'L', desc: 'Sum of length gained in FWD steps.' },
    { key: 'Displa_REV', label: 'Reverse displacement', unit: 'L', desc: 'Sum of length lost in REV steps.' },
    { key: 'Displa_STALL', label: 'Stall displacement', unit: 'L', desc: 'Sum of absolute length change in stalled steps.' },
    { key: 'Max_length', label: 'Maximum length', unit: 'L', desc: 'Longest length reached.' },
    { key: 'Stall_time', label: 'Stall time', unit: 'T', desc: 'Time spent stalled.' },
    { key: 'Average_stall_speed', label: 'Stall speed', unit: 'V', desc: 'Stall displacement divided by stall time.' },
    { key: 'Average_speed', label: 'Average speed', unit: 'V', desc: 'Total displacement divided by lifetime.' },
    { key: 'FWD_Speed', label: 'Extension speed', unit: 'V', desc: 'Forward displacement divided by time spent extending.' },
    { key: 'REV_Speed', label: 'Retraction speed', unit: 'V', desc: 'Reverse displacement divided by time spent retracting.' },
    { key: 'Lifetime', label: 'Lifetime', unit: 'T', desc: 'Corrected: time from the first to the last tracked time point. Original script: time of the last time point since the start of the movie.' },
  ];
  const EXTRA = [
    { key: 'Mean_length', label: 'Mean length', unit: 'L', desc: 'Mean length over the time points where the cytoneme is present (length > 0).' },
    { key: 'Time_to_max', label: 'Time to max length', unit: 'T', desc: 'Time from the first tracked time point to maximum length.' },
    { key: 'Frac_FWD', label: 'Time extending', unit: '%', desc: 'Share of the lifetime spent in FWD steps.' },
    { key: 'Frac_REV', label: 'Time retracting', unit: '%', desc: 'Share of the lifetime spent in REV steps.' },
    { key: 'Frac_STALL', label: 'Time stalled', unit: '%', desc: 'Share of the lifetime spent stalled.' },
    { key: 'N_reversals', label: 'Direction reversals', unit: '', desc: 'Number of switches between extension and retraction (stalls ignored).' },
    { key: 'Reversal_rate', label: 'Reversal frequency', unit: '1/T', desc: 'Direction reversals per unit time.' },
    { key: 'Max_ext_rate', label: 'Peak extension rate', unit: 'V', desc: 'Fastest single extension step.' },
    { key: 'Max_ret_rate', label: 'Peak retraction rate', unit: 'V', desc: 'Fastest single retraction step.' },
    { key: 'Angle_at_max', label: 'Direction at max length', unit: 'deg', desc: 'Base-to-tip direction at maximum length (0 deg = right, counter-clockwise).' },
    { key: 'Mean_tortuosity', label: 'Mean tortuosity', unit: '', desc: 'Path length / straight base-tip distance, averaged over time points (1 = straight). Needs the v2 files from the FIJI plugin.' },
    { key: 'Start_time', label: 'Start time', unit: 'T', desc: 'Time of the first tracked time point.' },
    { key: 'End_time', label: 'End time', unit: 'T', desc: 'Time of the last tracked time point.' },
  ];
  const STATIC_PARAMS = [
    { key: 'Length', label: 'Length', unit: 'L', desc: 'Traced path length.' },
    { key: 'Euclidean', label: 'Base-tip distance', unit: 'L', desc: 'Straight-line distance from base to tip.' },
    { key: 'Tortuosity', label: 'Tortuosity', unit: '', desc: 'Length / base-tip distance (1 = straight).' },
    { key: 'Angle', label: 'Direction', unit: 'deg', desc: 'Base-to-tip direction (0 deg = right, counter-clockwise).' },
  ];

  const mean = a => (a.length ? a.reduce((s, x) => s + x, 0) / a.length : null);
  const sum = a => a.reduce((s, x) => s + x, 0);

  function sortIds(ids) {
    const allNum = ids.every(x => /^-?\d+(\.\d+)?$/.test(x));
    return ids.slice().sort(allNum ? (a, b) => Number(a) - Number(b) : (a, b) => (a < b ? -1 : a > b ? 1 : 0));
  }

  /** Split the rows of one dynamic sample into cytonemes. */
  function buildCytonemes(sample, mode) {
    const warnings = [];
    const byId = new Map();
    for (const r of sample.rows) {
      if (!byId.has(r.id)) byId.set(r.id, []);
      byId.get(r.id).push(r);
    }
    let out = [];
    if (mode === 'original') {
      for (const id of sortIds([...byId.keys()])) {
        const rows = byId.get(id);
        const times = rows.map(r => r.time);
        if (new Set(times).size !== times.length) {
          warnings.push(`ID ${id}: repeated time points - dropped, as the original script does.`);
          continue;
        }
        out.push({ id, rows });
      }
    } else {
      for (const id of sortIds([...byId.keys()])) {
        const segs = [[]];
        let replaced = 0;
        for (const r of byId.get(id)) {
          const seg = segs[segs.length - 1];
          const prev = seg[seg.length - 1];
          if (prev && r.time === prev.time) { seg[seg.length - 1] = r; replaced++; continue; }
          if (prev && r.time < prev.time) segs.push([r]); else seg.push(r);
        }
        if (replaced) warnings.push(`ID ${id}: ${replaced} time point(s) measured twice in a row - kept the later measurement.`);
        if (segs.length > 1) warnings.push(`ID ${id} was used for ${segs.length} different cytonemes (time goes backwards) - split into ${segs.map((_, i) => (i ? id + '-' + (i + 1) : id)).join(', ')}.`);
        segs.forEach((rows, i) => out.push({ id: i ? id + '-' + (i + 1) : id, rows }));
      }
    }
    const single = out.filter(c => c.rows.length < 2);
    if (single.length) warnings.push(`${single.length} cytoneme(s) with a single time point were skipped (${single.map(c => c.id).join(', ')}).`);
    out = out.filter(c => c.rows.length >= 2);
    return { cytonemes: out, warnings };
  }

  /** Typical frame interval of a sample (most common positive time step). */
  function frameInterval(cyts) {
    const counts = new Map();
    for (const c of cyts) for (let i = 1; i < c.rows.length; i++) {
      const d = +(c.rows[i].time - c.rows[i - 1].time).toFixed(6);
      if (d > 0) counts.set(d, (counts.get(d) || 0) + 1);
    }
    let best = null, n = 0;
    for (const [d, k] of counts) if (k > n || (k === n && d < best)) { best = d; n = k; }
    return best || 1;
  }

  function classify(steps, opts) {
    const avg = mean(steps.map(Math.abs));
    const thr = opts.stallMode === 'absolute' ? opts.stallAbs : opts.factor * avg;
    return steps.map(s => (s > thr ? 'FWD' : s < -thr ? 'REV' : 'STALL'));
  }

  function circMean(degs) {
    if (!degs.length) return null;
    let x = 0, y = 0;
    for (const d of degs) { x += Math.cos(d * Math.PI / 180); y += Math.sin(d * Math.PI / 180); }
    return Math.atan2(y, x) * 180 / Math.PI;
  }

  /** Parameters of one cytoneme. ctx: { mode, opts, timegap, tmin, tmax } */
  function cytonemeParams(c, ctx) {
    const { mode, opts } = ctx;
    const L = c.rows.map(r => r.length), T = c.rows.map(r => r.time);
    const steps = [], stepDt = [];
    for (let i = 1; i < L.length; i++) { steps.push(L[i] - L[i - 1]); stepDt.push(T[i] - T[i - 1]); }
    const cls = classify(steps, opts);
    const p = {};
    p.Average_stepsize = mean(steps.map(Math.abs));
    const tMax = Math.max(...T), tMin = Math.min(...T);
    const life = mode === 'original' ? tMax : tMax - tMin;
    for (const k of ['FWD', 'REV', 'STALL']) {
      const idx = cls.map((x, i) => (x === k ? i : -1)).filter(i => i >= 0);
      const s = idx.map(i => steps[i]);
      const displ = sum(s.map(Math.abs));
      const keyAvg = { FWD: 'Ave_FWD_stepsize', REV: 'Ave_REV_stepsize', STALL: 'Ave_STALL_stepsize' }[k];
      const keyDis = { FWD: 'Displa_FWD', REV: 'Displa_REV', STALL: 'Displa_STALL' }[k];
      const keySpd = { FWD: 'FWD_Speed', REV: 'REV_Speed', STALL: 'Average_stall_speed' }[k];
      const tIn = mode === 'original' ? idx.length * ctx.timegap : sum(idx.map(i => stepDt[i]));
      if (!idx.length) {
        p[keyAvg] = null; p[keyDis] = mode === 'original' ? null : 0; p[keySpd] = null;
      } else {
        p[keyAvg] = k === 'STALL' ? mean(s.map(Math.abs)) : mean(s);
        p[keyDis] = displ;
        p[keySpd] = mode === 'original' ? displ / ((idx.length + 1) * ctx.timegap) : (tIn > 0 ? displ / tIn : null);
      }
      if (k === 'STALL') p.Stall_time = tIn;
      p['Frac_' + k] = life > 0 ? 100 * sum(idx.map(i => stepDt[i])) / (tMax - tMin) : null;
    }
    p.Total_Displacement = sum(steps.map(Math.abs));
    p.Max_length = Math.max(...L);
    p.Average_speed = life > 0 ? p.Total_Displacement / life : null;
    p.Lifetime = life;
    // extras
    const present = c.rows.filter(r => r.length > 0);
    p.Mean_length = present.length ? mean(present.map(r => r.length)) : 0;
    const iMax = L.indexOf(p.Max_length);
    p.Time_to_max = T[iMax] - tMin;
    const moving = cls.filter(x => x !== 'STALL');
    let rev = 0; for (let i = 1; i < moving.length; i++) if (moving[i] !== moving[i - 1]) rev++;
    p.N_reversals = rev;
    p.Reversal_rate = tMax > tMin ? rev / (tMax - tMin) : null;
    const rates = steps.map((s, i) => (stepDt[i] > 0 ? s / stepDt[i] : 0));
    p.Max_ext_rate = Math.max(0, ...rates);
    p.Max_ret_rate = Math.max(0, ...rates.map(x => -x));
    p.Angle_at_max = c.rows[iMax].angle ?? null;
    const torts = present.map(r => (r.tort != null ? r.tort : (r.euclid > 0 ? r.length / r.euclid : null))).filter(x => x != null);
    p.Mean_tortuosity = torts.length ? mean(torts) : null;
    p.Start_time = tMin; p.End_time = tMax;
    const censStart = tMin <= ctx.tmin && L[0] > 0, censEnd = tMax >= ctx.tmax && L[L.length - 1] > 0;
    p.Censored = censStart && censEnd ? 'start+end' : censStart ? 'start' : censEnd ? 'end' : 'no';
    p.N_timepoints = L.length;
    p.tip = { x: c.rows[iMax].xf, y: c.rows[iMax].yf };
    p.base = { x: mean(present.map(r => r.xi).filter(v => v != null)), y: mean(present.map(r => r.yi).filter(v => v != null)) };
    // per time point series for the heatmaps (first point has step 0, status NA as in R)
    p.series = c.rows.map((r, i) => ({ time: r.time, rel: r.time - tMin, length: r.length, step: i ? steps[i - 1] : 0, status: i ? cls[i - 1] : null }));
    return p;
  }

  /**
   * Run the full analysis.
   * samples: parsed files (CA.parseFile) with .group/.sample possibly edited, .include
   * opts: { mode: 'corrected'|'original', factor: 0.5, stallMode: 'relative'|'absolute', stallAbs }
   */
  function analyze(samples, opts) {
    opts = Object.assign({ mode: 'corrected', factor: 0.5, stallMode: 'relative', stallAbs: 0.5 }, opts || {});
    const mode = opts.mode;
    const cytonemes = [], structures = [], perSample = [], warnings = [];
    for (const s of samples) {
      if (s.include === false) continue;
      if (s.mode === 'static') {
        const rows = s.rows.filter(r => r.length > 0);
        const sameId = rows.every(x => x.id === rows[0].id); // legacy static files store the image title as ID
        rows.forEach((r, i) => structures.push({
          Group: s.group, Sample: s.sample, File: s.name, CytonemeID: sameId ? String(i + 1) : r.id,
          Length: r.length, Euclidean: r.euclid, Tortuosity: r.tort != null ? r.tort : (r.euclid > 0 ? r.length / r.euclid : null), Angle: r.angle,
          x: r.xf, y: r.yf, bx: r.xi, by: r.yi,
        }));
        perSample.push({ group: s.group, sample: s.sample, file: s.name, mode: 'static', n: rows.length });
        continue;
      }
      const built = buildCytonemes(s, mode);
      built.warnings.forEach(w => warnings.push(`${s.name}: ${w}`));
      const cyts = built.cytonemes;
      if (!cyts.length) { warnings.push(`${s.name}: no cytoneme with two or more time points.`); continue; }
      const allT = s.rows.map(r => r.time);
      const last = cyts[cyts.length - 1].rows;
      const ctx = {
        mode, opts,
        // the R script uses the first time step of the last cytoneme for every cytoneme
        timegap: mode === 'original' ? last[1].time - last[0].time : frameInterval(cyts),
        tmin: Math.min(...allT), tmax: Math.max(...allT),
      };
      let nCens = 0;
      for (const c of cyts) {
        const p = cytonemeParams(c, ctx);
        if (p.Censored !== 'no') nCens++;
        cytonemes.push(Object.assign({ Genotype: s.group, Sample: s.sample, File: s.name, CytonemeID: c.id }, p));
      }
      perSample.push({ group: s.group, sample: s.sample, file: s.name, mode: 'dynamic', n: cyts.length, frameInterval: frameInterval(cyts), duration: ctx.tmax - ctx.tmin, censored: nCens });
    }
    return { cytonemes, structures, perSample, warnings, opts };
  }

  CA.PARAMS = PARAMS; CA.EXTRA = EXTRA; CA.STATIC_PARAMS = STATIC_PARAMS;
  CA.analyze = analyze; CA.buildCytonemes = buildCytonemes; CA.circMean = circMean;
  if (typeof module !== 'undefined' && module.exports) module.exports = CA;
})(typeof window !== 'undefined' ? window : globalThis);
