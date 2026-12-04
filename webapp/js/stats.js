/* Cytoneme Dynamics Analyzer - statistics helpers (no dependencies except jStat
 * for t / chi-square distribution functions when available). */
(function (root) {
  'use strict';
  const CA = root.CA || (root.CA = {});
  const J = () => root.jStat || (typeof require !== 'undefined' ? require('jstat') : null);

  const finite = a => a.filter(x => x !== null && x !== undefined && Number.isFinite(x));
  const mean = a => a.reduce((s, x) => s + x, 0) / a.length;
  function quantile(sorted, p) { // R type 7
    if (!sorted.length) return null;
    const h = (sorted.length - 1) * p, lo = Math.floor(h);
    return sorted[lo] + (h - lo) * ((sorted[lo + 1] ?? sorted[lo]) - sorted[lo]);
  }
  function describe(values) {
    const a = finite(values); const n = a.length;
    if (!n) return { n: 0, mean: null, median: null, sd: null, sem: null, min: null, max: null, q1: null, q3: null };
    const s = a.slice().sort((x, y) => x - y); const m = mean(a);
    const sd = n > 1 ? Math.sqrt(a.reduce((t, x) => t + (x - m) ** 2, 0) / (n - 1)) : null;
    return { n, mean: m, median: quantile(s, 0.5), sd, sem: sd !== null ? sd / Math.sqrt(n) : null, min: s[0], max: s[n - 1], q1: quantile(s, 0.25), q3: quantile(s, 0.75) };
  }

  function ranks(a) { // average ranks for ties
    const idx = a.map((v, i) => [v, i]).sort((x, y) => x[0] - y[0]);
    const r = new Array(a.length); let ties = 0;
    for (let i = 0; i < idx.length;) {
      let j = i; while (j + 1 < idx.length && idx[j + 1][0] === idx[i][0]) j++;
      const rk = (i + j) / 2 + 1; for (let k = i; k <= j; k++) r[idx[k][1]] = rk;
      const t = j - i + 1; ties += t ** 3 - t; i = j + 1;
    }
    return { r, ties };
  }
  function pearson(x, y) {
    const n = x.length; if (n < 3) return null;
    const mx = mean(x), my = mean(y); let sxy = 0, sxx = 0, syy = 0;
    for (let i = 0; i < n; i++) { sxy += (x[i] - mx) * (y[i] - my); sxx += (x[i] - mx) ** 2; syy += (y[i] - my) ** 2; }
    return sxx && syy ? sxy / Math.sqrt(sxx * syy) : null;
  }
  /** Correlation matrix. rows: array of objects; keys: columns; method pearson|spearman; use complete|pairwise */
  function corMatrix(rows, keys, method, use) {
    const ok = v => v !== null && v !== undefined && Number.isFinite(v);
    let data = rows;
    if (use === 'complete') data = rows.filter(r => keys.every(k => ok(r[k])));
    const M = keys.map(() => keys.map(() => null)); const N = keys.map(() => keys.map(() => 0));
    for (let i = 0; i < keys.length; i++) for (let j = 0; j <= i; j++) {
      const pr = data.filter(r => ok(r[keys[i]]) && ok(r[keys[j]]));
      let x = pr.map(r => r[keys[i]]), y = pr.map(r => r[keys[j]]);
      if (method === 'spearman') { x = ranks(x).r; y = ranks(y).r; }
      const c = i === j ? (pr.length > 1 ? 1 : null) : pearson(x, y);
      M[i][j] = M[j][i] = c; N[i][j] = N[j][i] = pr.length;
    }
    return { M, N, nComplete: data.length };
  }

  const normCdf = z => { // Abramowitz-Stegun 7.1.26 via erf
    const t = 1 / (1 + 0.3275911 * Math.abs(z) / Math.SQRT2);
    const e = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * Math.exp(-(z * z) / 2);
    return z >= 0 ? (1 + e) / 2 : (1 - e) / 2;
  };

  /** Two-sided Mann-Whitney U (Wilcoxon rank-sum). Exact when n small and no ties (as R). */
  function mannWhitney(a, b) {
    a = finite(a); b = finite(b); const n1 = a.length, n2 = b.length;
    if (n1 < 2 || n2 < 2) return null;
    const { r, ties } = ranks(a.concat(b));
    const R1 = r.slice(0, n1).reduce((s, x) => s + x, 0);
    const W = R1 - n1 * (n1 + 1) / 2; // R's W statistic
    let p;
    if (n1 < 50 && n2 < 50 && ties === 0) {
      // exact null distribution of W: P(m,n,u) = m/(m+n) P(m-1,n,u-n) + n/(m+n) P(m,n-1,u)
      const max = n1 * n2;
      let prev = Array.from({ length: n2 + 1 }, () => { const z = new Float64Array(max + 1); z[0] = 1; return z; }); // m = 0
      for (let m = 1; m <= n1; m++) {
        const cur = [new Float64Array(max + 1)]; cur[0][0] = 1; // n = 0
        for (let n = 1; n <= n2; n++) {
          const z = new Float64Array(max + 1), A = prev[n], B = cur[n - 1], fa = m / (m + n), fb = n / (m + n);
          for (let u = 0; u <= m * n; u++) z[u] = (u >= n ? fa * A[u - n] : 0) + fb * B[u];
          cur.push(z);
        }
        prev = cur;
      }
      const dist = prev[n2];
      const cdf = w => { let t = 0; for (let u = 0; u <= w; u++) t += dist[u]; return t; };
      p = W > max / 2 ? 2 * (1 - cdf(W - 1)) : 2 * cdf(W);
    } else {
      const mu = n1 * n2 / 2, N = n1 + n2;
      const sigma = Math.sqrt(n1 * n2 / 12 * ((N + 1) - ties / (N * (N - 1))));
      const z = (W - mu - Math.sign(W - mu) * 0.5) / sigma; // continuity correction
      p = 2 * (1 - normCdf(Math.abs(z)));
    }
    // Cliff's delta effect size
    let gt = 0, lt = 0; for (const x of a) for (const y of b) { if (x > y) gt++; else if (x < y) lt++; }
    return { test: 'Mann-Whitney U', W, p: Math.min(1, p), delta: (gt - lt) / (n1 * n2), n1, n2 };
  }

  function kruskal(groups) {
    groups = groups.map(finite).filter(g => g.length);
    if (groups.length < 2) return null;
    const all = groups.flat(); const N = all.length; const { r, ties } = ranks(all);
    let off = 0, H = 0;
    for (const g of groups) { const R = r.slice(off, off + g.length).reduce((s, x) => s + x, 0); H += R * R / g.length; off += g.length; }
    H = 12 / (N * (N + 1)) * H - 3 * (N + 1);
    H /= 1 - ties / (N ** 3 - N);
    const df = groups.length - 1; const js = J();
    return { test: 'Kruskal-Wallis', H, df, p: js ? 1 - js.chisquare.cdf(H, df) : null };
  }

  function welch(a, b) {
    a = finite(a); b = finite(b); if (a.length < 2 || b.length < 2) return null;
    const da = describe(a), db = describe(b);
    const va = da.sd ** 2 / a.length, vb = db.sd ** 2 / b.length;
    if (va + vb === 0) return null;
    const t = (da.mean - db.mean) / Math.sqrt(va + vb);
    const df = (va + vb) ** 2 / (va ** 2 / (a.length - 1) + vb ** 2 / (b.length - 1));
    const js = J();
    return { test: "Welch's t", t, df, p: js ? 2 * (1 - js.studentt.cdf(Math.abs(t), df)) : null, n1: a.length, n2: b.length };
  }

  function bh(ps) { // Benjamini-Hochberg
    const m = ps.length; const o = ps.map((p, i) => [p, i]).filter(x => x[0] !== null).sort((x, y) => y[0] - x[0]);
    const out = ps.map(() => null); let min = 1;
    o.forEach(([p, i], k) => { const rank = o.length - k; min = Math.min(min, p * o.length / rank); out[i] = min; });
    return out;
  }

  /** LOESS like R's loess(): degree 2, tricube weights, span 0.75. Returns {x:[],y:[]} on a grid. */
  function loess(x, y, span = 0.75, nOut = 80) {
    const pts = x.map((v, i) => [v, y[i]]).filter(p => Number.isFinite(p[0]) && Number.isFinite(p[1]));
    const n = pts.length; if (n < 6 || new Set(pts.map(p => p[0])).size < 4) return null;
    const xs = pts.map(p => p[0]), ys = pts.map(p => p[1]);
    const q = Math.max(3, Math.floor(n * span));
    const lo = Math.min(...xs), hi = Math.max(...xs);
    const gx = Array.from({ length: nOut }, (_, i) => lo + (hi - lo) * i / (nOut - 1));
    const gy = gx.map(x0 => {
      const d = xs.map(v => Math.abs(v - x0)); const ds = d.slice().sort((a, b) => a - b);
      let h = ds[q - 1]; if (span > 1) h *= span; if (h <= 0) h = 1e-12;
      // weighted least squares for a + b(x-x0) + c(x-x0)^2
      const S = [[0, 0, 0], [0, 0, 0], [0, 0, 0]], B = [0, 0, 0];
      for (let i = 0; i < n; i++) {
        const u = d[i] / h; if (u >= 1) continue; const w = (1 - u ** 3) ** 3;
        const t = xs[i] - x0, v = [1, t, t * t];
        for (let a = 0; a < 3; a++) { B[a] += w * v[a] * ys[i]; for (let b = 0; b < 3; b++) S[a][b] += w * v[a] * v[b]; }
      }
      const sol = solve3(S, B); return sol ? sol[0] : null;
    });
    return { x: gx, y: gy };
  }
  function solve3(A, b) {
    const M = A.map((r, i) => r.concat(b[i]));
    for (let c = 0; c < 3; c++) {
      let p = c; for (let r = c + 1; r < 3; r++) if (Math.abs(M[r][c]) > Math.abs(M[p][c])) p = r;
      if (Math.abs(M[p][c]) < 1e-12) return null; [M[c], M[p]] = [M[p], M[c]];
      for (let r = 0; r < 3; r++) if (r !== c) { const f = M[r][c] / M[c][c]; for (let k = c; k < 4; k++) M[r][k] -= f * M[c][k]; }
    }
    return M.map((r, i) => r[3] / r[i]);
  }

  /** Complete-linkage hierarchical clustering order (R hclust conventions). vecs: equal-length arrays. */
  function hclustOrder(vecs) {
    const n = vecs.length; if (n < 3) return vecs.map((_, i) => i);
    const D = vecs.map(a => vecs.map(b => Math.sqrt(a.reduce((s, v, k) => s + (v - b[k]) ** 2, 0))));
    let clusters = vecs.map((_, i) => ({ id: -(i + 1), members: [i] }));
    const merges = [];
    const dist = (A, B) => { let m = 0; for (const i of A.members) for (const j of B.members) if (D[i][j] > m) m = D[i][j]; return m; };
    while (clusters.length > 1) {
      let bi = 0, bj = 1, bd = Infinity;
      for (let i = 0; i < clusters.length; i++) for (let j = i + 1; j < clusters.length; j++) {
        const d = dist(clusters[i], clusters[j]); if (d < bd) { bd = d; bi = i; bj = j; }
      }
      let A = clusters[bi], B = clusters[bj];
      // R: singletons first (smaller index first), then earlier clusters
      const keyOf = c => (c.id < 0 ? [0, -c.id] : [1, c.id]);
      const ka = keyOf(A), kb = keyOf(B);
      if (ka[0] > kb[0] || (ka[0] === kb[0] && ka[1] > kb[1])) [A, B] = [B, A];
      merges.push([A, B]);
      const C = { id: merges.length, members: A.members.concat(B.members) };
      clusters = clusters.filter((_, k) => k !== bi && k !== bj); clusters.push(C);
    }
    return clusters[0].members;
  }

  Object.assign(CA, { describe, corMatrix, mannWhitney, kruskal, welch, bh, loess, hclustOrder, quantile });
  if (typeof module !== 'undefined' && module.exports) module.exports = CA;
})(typeof window !== 'undefined' ? window : globalThis);
