/* Cytoneme Dynamics Analyzer - user interface. */
{
  'use strict';
  const CA = window.CA;
  const $ = s => document.querySelector(s);
  const esc = CA.esc, fmt = CA.fmt;
  const EXAMPLES = [
    ['WT', 'Wild type_Sample_1.csv'], ['WT', 'Wild type_Sample_2.csv'],
    ['ApGAL4-botvRNAi', 'ApGAL4-botvRNAi_Sample_1.csv'], ['ApGAL4-botvRNAi', 'ApGAL4-botvRNAi_Sample_2.csv'],
  ];
  const ALLP = () => [...CA.PARAMS, ...CA.EXTRA];

  const state = {
    files: [], groupOrder: [], res: null, tab: 'compare', example: false,
    s: { mode: 'corrected', factor: 0.5, stallMode: 'relative', stallAbs: 0.5, palette: 'default', corrMethod: 'pearson', uLen: 'µm', uTime: 'min' },
    v: { param: 'Lifetime', x: 'Lifetime', y: 'Total_Displacement', heatGroup: null, heatAxis: 'rel', align: 'start', corrScope: 'all', mapFile: null, sparam: 'Length' },
  };
  try { Object.assign(state.s, JSON.parse(localStorage.getItem('cda-settings') || '{}')); } catch (e) { /* storage unavailable */ }
  state.s.mode = 'corrected';
  const saveSettings = () => { try { localStorage.setItem('cda-settings', JSON.stringify(state.s)); } catch (e) { /* ignore */ } };
  // graph style (colours, sizes, fonts...) kept per viewer
  state.style = JSON.parse(JSON.stringify(CA.STYLE_DEFAULTS));
  try { const saved = JSON.parse(localStorage.getItem('cda-style') || 'null'); if (saved) Object.assign(state.style, saved); else if (state.s.palette) state.style.palette = state.s.palette; } catch (e) { /* storage unavailable */ }
  const saveStyle = () => { try { localStorage.setItem('cda-style', JSON.stringify(state.style)); } catch (e) { /* ignore */ } };

  // ---------- theme for figures ----------
  const LIGHT = { '--bg': '#ffffff', '--ink': '#0f1a14', '--muted': '#56645c', '--grid': '#e8ecea', '--axis': '#9aa6a0', '--neg': '#d6604d', '--mid': '#efefef', '--pos': '#2c7bb6', '--fwd': '#00a383', '--rev': '#f47230', '--stall': '#b9c0bd',
    '--s1': '#257de0', '--s2': '#f47230', '--s3': '#00b894', '--s4': '#f2a600', '--s5': '#ee7fac', '--s6': '#008a17', '--s7': '#6a4ce2', '--s8': '#ec4647' };
  function theme() {
    const cs = getComputedStyle(document.documentElement);
    const white = state.style.background === 'white';
    const v = n => (white ? LIGHT[n] : cs.getPropertyValue(n).trim());
    return {
      bg: v('--bg'), ink: v('--ink'), muted: v('--muted'), grid: v('--grid'), axis: v('--axis'),
      neg: v('--neg'), mid: v('--mid'), pos: v('--pos'), fwd: v('--fwd'), rev: v('--rev'), stall: v('--stall'),
      series: [1, 2, 3, 4, 5, 6, 7, 8].map(i => v('--s' + i)), font: '"Public Sans", system-ui, sans-serif',
    };
  }
  const ctx = () => CA.makeCtx(theme(), state.res, { groupOrder: state.groupOrder, style: state.style, units: { length: state.s.uLen, time: state.s.uTime } });

  // ---------- loading files ----------
  let uid = 0;
  async function addFiles(items, fromExample) {
    if (!fromExample && state.example) { state.files = []; state.groupOrder = []; state.example = false; }
    const parents = new Set(items.map(it => it.folder).filter(Boolean));
    const useFolder = parents.size >= 2;
    for (const it of items) {
      try {
        const f = CA.parseFile(it.text, it.name, useFolder ? it.folder : (fromExample ? it.folder : null));
        f.uid = ++uid; f.include = true;
        if (state.files.some(o => o.name === f.name && o.group === f.group && o.sample === f.sample)) { f.warnings.unshift('A file with the same name was already loaded.'); }
        state.files.push(f);
        const u = f.rows.length && f.unit; if (u) state.s.uLen = u === 'um' ? 'µm' : u;
        if (f.timeUnit) state.s.uTime = f.timeUnit;
      } catch (e) {
        state.files.push({ uid: ++uid, name: it.name, error: e.message, include: false, rows: [], warnings: [] });
      }
    }
    syncGroups(); syncSettingsUI(); run();
  }
  function syncGroups() {
    const present = [...new Set(state.files.filter(f => !f.error).map(f => f.group))];
    state.groupOrder = state.groupOrder.filter(g => present.includes(g)).concat(present.filter(g => !state.groupOrder.includes(g)));
  }
  async function readFileList(list) {
    const items = [];
    for (const file of list) {
      if (/^\./.test(file.name) || /\.(png|jpe?g|tiff?|zip|roi|pdf|docx?)$/i.test(file.name)) continue;
      if (file.size > 20e6) continue;
      const rel = file.webkitRelativePath || file._path || '';
      const parts = rel.split('/').filter(Boolean);
      items.push({ name: file.name, folder: parts.length >= 2 ? parts[parts.length - 2] : null, text: await file.text() });
    }
    if (!items.length) { alertWarn('No measurement files found in that selection.'); return; }
    addFiles(items, false);
  }
  function walkEntry(entry, path, out) {
    return new Promise(res => {
      if (entry.isFile) entry.file(f => { f._path = path + f.name; out.push(f); res(); }, () => res());
      else if (entry.isDirectory) {
        const reader = entry.createReader(); const all = [];
        const next = () => reader.readEntries(async ents => {
          if (!ents.length) { for (const e of all) await walkEntry(e, path + entry.name + '/', out); res(); }
          else { all.push(...ents); next(); }
        }, () => res());
        next();
      } else res();
    });
  }
  async function loadExamples() {
    try {
      const items = await Promise.all(EXAMPLES.map(async ([g, n]) => {
        const r = await fetch('examples/' + encodeURIComponent(n)); if (!r.ok) throw new Error(n);
        return { name: n, folder: g, text: await r.text() };
      }));
      state.files = []; state.groupOrder = []; state.example = true;
      await addFiles(items, true);
    } catch (e) { render(); }
  }
  function alertWarn(msg) { $('#warns').innerHTML = `<div class="warns">${esc(msg)}</div>`; }

  // ---------- analysis ----------
  function run() {
    const opts = { mode: state.s.mode, factor: state.s.factor, stallMode: state.s.stallMode, stallAbs: state.s.stallAbs };
    state.res = CA.analyze(state.files.filter(f => !f.error), opts);
    if (!state.res.cytonemes.length && state.res.structures.length && state.tab !== 'tables' && state.tab !== 'methods') state.tab = 'static';
    render();
  }

  // ---------- sidebar ----------
  function renderFiles() {
    $('#files').innerHTML = state.files.map(f => {
      if (f.error) return `<div class="file"><span></span><span class="nm">${esc(f.name)}</span><button class="icon" data-rm="${f.uid}" aria-label="Remove">✕</button><div class="w">Could not read: ${esc(f.error)}</div></div>`;
      const nCyt = new Set(f.rows.map(r => r.id)).size;
      return `<div class="file">
        <input type="checkbox" data-inc="${f.uid}" ${f.include ? 'checked' : ''} aria-label="Include ${esc(f.name)}">
        <span class="nm">${esc(f.name)}</span>
        <button class="icon" data-rm="${f.uid}" aria-label="Remove ${esc(f.name)}">✕</button>
        <div class="meta"><input type="text" value="${esc(f.group)}" data-grp="${f.uid}" aria-label="Group" list="grpList"><input type="text" value="${esc(f.sample)}" data-smp="${f.uid}" aria-label="Sample"></div>
        <div class="tags"><span class="badge">${f.mode === 'static' ? 'Static' : 'Time lapse'}</span><span class="badge ${f.format === 'v2' ? '' : 'old'}">${f.format === 'v2' ? 'Plugin v2' : 'Macro file'}</span>${f.mode === 'static' ? f.rows.length + ' traces' : nCyt + ' cytonemes, ' + f.rows.length + ' traces'}</div>
        ${f.warnings.length ? `<div class="w">${f.warnings.map(esc).join('<br>')}</div>` : ''}
      </div>`;
    }).join('') + `<datalist id="grpList">${state.groupOrder.map(g => `<option value="${esc(g)}">`).join('')}</datalist>`;
  }
  function renderGroups() {
    const c = ctx();
    $('#groupBox').hidden = !state.groupOrder.length;
    $('#groups').innerHTML = state.groupOrder.map((g, i) => `<div class="grp"><input type="color" value="${c.color(g)}" data-gcolor="${esc(g)}" aria-label="Colour of ${esc(g)}" title="Change the colour of ${esc(g)}"><span>${esc(g)}</span>
 <button class="icon" data-up="${i}" ${i ? '' : 'disabled'} aria-label="Move ${esc(g)} up">▲</button><button class="icon" data-down="${i}" ${i < state.groupOrder.length - 1 ? '' : 'disabled'} aria-label="Move ${esc(g)} down">▼</button></div>`).join('');
  }
  function renderWarnings() {
    const w = state.res ? state.res.warnings : [];
    $('#warns').innerHTML = w.length ? `<div class="warns"><b>${w.length} note${w.length > 1 ? 's' : ''} from the analysis</b><ul>${w.map(x => `<li>${esc(x)}</li>`).join('')}</ul></div>` : '';
  }
  function syncSettingsUI() {
    const s = state.s;
    $('#stallRel').checked = s.stallMode === 'relative'; $('#stallAbsR').checked = s.stallMode === 'absolute';
    $('#factor').value = s.factor; $('#factorOut').textContent = (+s.factor).toFixed(2);
    $('#stallAbs').value = s.stallAbs; $('#factorField').hidden = s.stallMode !== 'relative'; $('#absField').hidden = s.stallMode !== 'absolute';
    $('#uLen').value = s.uLen; $('#uTime').value = s.uTime; $('#corrMethod').value = s.corrMethod;
  }

  // ---------- tabs ----------
  const TABS = [
    ['compare', 'Compare groups'], ['relations', 'Relationships'], ['dynamics', 'Dynamics'],
    ['space', 'Direction & space'], ['static', 'Static images'], ['tables', 'Tables & export'], ['methods', 'Methods'],
  ];
  function availableTabs() {
    const r = state.res; const dyn = r && r.cytonemes.length; const st = r && r.structures.length;
    const coords = dyn && r.cytonemes.some(c => c.tip.x != null);
    return TABS.filter(([k]) => (k === 'static' ? st : ['compare', 'relations', 'dynamics'].includes(k) ? dyn : k === 'space' ? coords : true));
  }
  function render() {
    renderFiles(); renderGroups(); renderWarnings();
    const tabs = availableTabs();
    if (!tabs.some(t => t[0] === state.tab)) state.tab = tabs[0][0];
    $('#tabs').innerHTML = tabs.map(([k, l]) => `<button role="tab" aria-selected="${k === state.tab}" data-tab="${k}">${l}</button>`).join('');
    $('#banner').innerHTML = state.example
      ? `<div class="banner"><span><b>Example data</b> · wild type vs <i>ap&gt;botv</i> RNAi, 2 discs each (Barbosa &amp; Kornberg 2022). Add your files to replace it.</span><label class="btn small primary" for="fileIn">Add my files</label></div>`
      : (!state.files.length ? `<div class="banner"><span>No files loaded.</span><button class="small" id="exBtn">Load example data</button></div>` : '');
    const P = $('#panels'); purge(P);
    if (!state.res || (!state.res.cytonemes.length && !state.res.structures.length)) {
      P.innerHTML = `<div class="empty">Load measurement files to see the analysis.</div>`; return;
    }
    ({ compare: tabCompare, relations: tabRelations, dynamics: tabDynamics, space: tabSpace, static: tabStatic, tables: tabTables, methods: tabMethods })[state.tab](P);
  }
  function purge(P) { P.querySelectorAll('.js-plotly-plot').forEach(d => window.Plotly && Plotly.purge(d)); P.innerHTML = ''; figs.clear(); }

  // ---------- figure cards ----------
  const figs = new Map(); let figN = 0;
  function card(fig, cls, caption) {
    const id = 'f' + (++figN);
    figs.set(id, fig);
    return `<figure class="card"><div class="plot ${cls || ''}" id="${id}"></div><figcaption><span>${caption || ''}</span><span class="dl"><button class="small" data-png="${id}">PNG</button><button class="small" data-svg="${id}">SVG</button></span></figcaption></figure>`;
  }
  const PLOT_CFG = { responsive: true, displaylogo: false, modeBarButtonsToRemove: ['lasso2d', 'select2d', 'autoScale2d'] };
  function draw(root) {
    if (!window.Plotly) { root.querySelectorAll('.plot').forEach(d => { d.innerHTML = '<p class="empty">The plotting library (vendor/plotly-2.35.2.min.js) could not load. Reload the page; if this persists, the vendor folder is missing from the site.</p>'; }); return; }
    const pending = [...root.querySelectorAll('.plot')];
    const io = new IntersectionObserver(ents => ents.forEach(e => {
      if (!e.isIntersecting) return; io.unobserve(e.target);
      const fig = figs.get(e.target.id); if (!fig) return;
      const layout = Object.assign({}, fig.layout); if (!e.target.classList.contains('tall')) delete layout.height; else e.target.style.height = (layout.height || 460) + 'px';
      Plotly.newPlot(e.target, fig.data, layout, Object.assign({ toImageButtonOptions: { filename: fig.name, scale: 3 } }, PLOT_CFG));
    }), { rootMargin: '300px' });
    pending.forEach(d => io.observe(d));
  }
  function exportSize(fig) {
    const st = state.style; const w = +st.exportWidth || 900;
    return { width: w, height: fig.layout.height ? Math.round(fig.layout.height * w / 900) : (+st.exportHeight || 700) };
  }
  function download(id, format) {
    const fig = figs.get(id); const el = document.getElementById(id);
    const sz = exportSize(fig);
    Plotly.downloadImage(el, { format, filename: fig.name, width: sz.width, height: sz.height, scale: format === 'png' ? +state.style.exportScale || 3 : 1 });
  }

  const opt = (list, sel) => list.map(p => `<option value="${p.key}" ${p.key === sel ? 'selected' : ''}>${esc(p.label)}</option>`).join('');
  function sel(id, label, html, extra) { return `<label class="field"><span>${label}</span><select id="${id}" ${extra || ''}>${html}</select></label>`; }

  // ---------- statistics table for one parameter ----------
  function statsBlock(rows, gk, key, groups) {
    const c = ctx(); const u = c.unitText(c.pinfo(key).unit);
    const byG = groups.map(g => rows.filter(r => r[gk] === g).map(r => r[key]).filter(Number.isFinite));
    const sampleMeans = groups.map(g => {
      const ss = [...new Set(rows.filter(r => r[gk] === g).map(r => r.Sample))];
      return ss.map(s => CA.describe(rows.filter(r => r[gk] === g && r.Sample === s).map(r => r[key])).mean).filter(Number.isFinite);
    });
    let html = `<div class="scroll"><table class="stats"><thead><tr><th>Group</th><th>Samples</th><th>n</th><th>Median [IQR]</th><th>Mean ± SEM</th></tr></thead><tbody>`;
    groups.forEach((g, i) => {
      const d = CA.describe(byG[i]);
      html += `<tr><td><span class="sw" style="display:inline-block;vertical-align:-2px;margin-right:6px;background:${c.color(g)}"></span>${esc(g)}</td><td class="n">${sampleMeans[i].length}</td><td class="n">${d.n}</td><td class="n">${fmt(d.median)} [${fmt(d.q1)}–${fmt(d.q3)}] ${esc(u)}</td><td class="n">${fmt(d.mean)} ± ${fmt(d.sem)}</td></tr>`;
    });
    html += '</tbody></table></div>';
    const pairs = []; for (let i = 0; i < groups.length; i++) for (let j = i + 1; j < groups.length; j++) pairs.push([i, j]);
    if (pairs.length) {
      const mw = pairs.map(([i, j]) => CA.mannWhitney(byG[i], byG[j]));
      const wt = pairs.map(([i, j]) => CA.welch(sampleMeans[i], sampleMeans[j]));
      const adjM = CA.bh(mw.map(m => (m ? m.p : null))), adjW = CA.bh(wt.map(m => (m && m.p !== null ? m.p : null)));
      const kw = groups.length > 2 ? CA.kruskal(byG) : null;
      const P = p => (p === null || p === undefined ? '–' : `<span class="${p < 0.05 ? 'sig' : ''}">${p < 0.0001 ? '<0.0001' : p.toFixed(4)}</span>`);
      html += `<div class="scroll"><table class="stats"><thead><tr><th>Comparison</th><th>Cytonemes: Mann-Whitney p${pairs.length > 1 ? ' (BH)' : ''}</th><th>Cliff's δ</th><th>Sample means: Welch p${pairs.length > 1 ? ' (BH)' : ''}</th></tr></thead><tbody>`;
      pairs.forEach(([i, j], k) => {
        html += `<tr><td>${esc(groups[i])} vs ${esc(groups[j])}</td><td class="n">${P(pairs.length > 1 ? adjM[k] : mw[k]?.p)}</td><td class="n">${mw[k] ? mw[k].delta.toFixed(2) : '–'}</td><td class="n">${wt[k] ? P(pairs.length > 1 ? adjW[k] : wt[k].p) + ` (${wt[k].n1} vs ${wt[k].n2})` : 'needs ≥ 2 samples per group'}</td></tr>`;
      });
      html += '</tbody></table></div>';
      if (kw) html += `<p class="note">Kruskal-Wallis across all groups: H = ${kw.H.toFixed(2)}, df = ${kw.df}, p = ${kw.p === null ? '–' : kw.p.toPrecision(3)}.</p>`;
      html += `<p class="note">Cytonemes from the same disc are not independent, so the cytoneme-level test overstates confidence. With several samples per group, report the sample-mean test (SuperPlot approach; large outlined markers in the plot are sample means).</p>`;
    }
    return html;
  }

  // ---------- tab: compare ----------
  function tabCompare(P) {
    const c = ctx(); const k = state.v.param;
    P.innerHTML = `<div class="panel">
      <div class="toolbar">${sel('selParam', 'Parameter', `<optgroup label="Core parameters">${opt(CA.PARAMS, k)}</optgroup><optgroup label="Additional">${opt(CA.EXTRA, k)}</optgroup>`)}</div>
      <p class="note" style="margin:-6px 0 0">${esc(c.pinfo(k).desc)}</p>
      <div class="grid2" style="align-items:start">${card(CA.violinFig(c, k), '', 'Violin + box; small markers are cytonemes, marker shape = sample.')}<div>${statsBlock(state.res.cytonemes, 'Genotype', k, c.groups)}</div></div>
      <h3>All parameters</h3>
      <div class="grid3">${ALLP().filter(p => !['Start_time', 'End_time'].includes(p.key)).map(p => card(CA.violinFig(c, p.key, { compact: true, box: true }), '', '')).join('')}</div>
    </div>`;
    $('#selParam').onchange = e => { state.v.param = e.target.value; render(); };
    draw(P);
  }

  // ---------- tab: relationships ----------
  function tabRelations(P) {
    const c = ctx(); const v = state.v;
    const scopes = [['all', 'All cytonemes'], ...c.groups.map(g => ['g:' + g, 'Group: ' + g]), ...state.res.perSample.filter(p => p.mode === 'dynamic').map(p => ['s:' + p.file, `Sample: ${p.group} · ${p.sample}`])];
    const rows = v.corrScope === 'all' ? state.res.cytonemes : v.corrScope.startsWith('g:') ? state.res.cytonemes.filter(r => r.Genotype === v.corrScope.slice(2)) : state.res.cytonemes.filter(r => r.File === v.corrScope.slice(2));
    const scopeLabel = (scopes.find(s => s[0] === v.corrScope) || scopes[0])[1];
    const useKeys = CA.PARAMS.map(p => p.key);
    P.innerHTML = `<div class="panel">
      <div class="toolbar">${sel('selX', 'x axis', opt(ALLP(), v.x))}${sel('selY', 'y axis', opt(ALLP(), v.y))}
        <button class="small" id="presetLife">y vs lifetime</button><button class="small" id="presetDisp">y vs total displacement</button></div>
      ${card(CA.scatterFig(c, v.x, v.y), '', 'Dashed lines: LOESS fit per group (span 0.75, as ggplot geom_smooth).')}
      <h3>Correlation between parameters</h3>
      <div class="toolbar">${sel('selScope', 'Cytonemes', scopes.map(([k, l]) => `<option value="${esc(k)}" ${k === v.corrScope ? 'selected' : ''}>${esc(l)}</option>`).join(''))}</div>
      ${card(CA.corrFig(c, rows, useKeys, scopeLabel, state.s.corrMethod, 'pairwise'), 'tall', 'Pairwise complete observations; hover for n.')}
    </div>`;
    $('#selX').onchange = e => { v.x = e.target.value; render(); };
    $('#selY').onchange = e => { v.y = e.target.value; render(); };
    $('#presetLife').onclick = () => { v.x = 'Lifetime'; render(); };
    $('#presetDisp').onclick = () => { v.x = 'Total_Displacement'; render(); };
    $('#selScope').onchange = e => { v.corrScope = e.target.value; render(); };
    // make the correlation figure square-ish
    const f = [...figs.values()].pop(); f.layout.height = Math.min(820, Math.max(520, P.clientWidth * 0.8));
    draw(P);
  }

  // ---------- tab: dynamics ----------
  function tabDynamics(P) {
    const c = ctx(); const v = state.v;
    if (!c.groups.includes(v.heatGroup)) v.heatGroup = c.groups[0];
    const g = v.heatGroup;
    P.innerHTML = `<div class="panel">
      <div class="toolbar">${sel('selHG', 'Group', c.groups.map(x => `<option ${x === g ? 'selected' : ''}>${esc(x)}</option>`).join(''))}
        ${sel('selHA', 'Time axis', `<option value="rel" ${v.heatAxis === 'rel' ? 'selected' : ''}>Since first trace (aligned)</option><option value="abs" ${v.heatAxis === 'abs' ? 'selected' : ''}>Movie time</option>`)}</div>
      <p class="note" style="margin:-6px 0 0">One row per cytoneme, ordered by hierarchical clustering of their length profiles, as in the R pipeline.</p>
      <div class="grid2">${['length', 'step', 'status'].map(k => card(CA.heatFig(c, g, k, v.heatAxis), 'tall', '')).join('')}${card(CA.transitionFig(c, g), 'tall', 'Probability that a step of one type is followed by each type.')}</div>
      <h3>Length over time</h3>
      <div class="toolbar">${sel('selAl', 'Align cytonemes at', `<option value="start" ${v.align === 'start' ? 'selected' : ''}>First trace</option><option value="peak" ${v.align === 'peak' ? 'selected' : ''}>Maximum length</option>`)}</div>
      ${card(CA.trajFig(c, v.align), '', 'Thin lines: individual cytonemes. Bands: 95% confidence interval of the mean, shown where ≥ 20% of cytonemes contribute.')}
      <div class="grid2">${card(CA.stateBudgetFig(c), 'tall', '')}${card(CA.survivalFig(c), '', 'Cytonemes already present at the first frame or still present at the last are censored.')}</div>
      ${card(CA.activityFig(c), '', 'Number of traced cytonemes longer than zero at each time point, per sample.')}
    </div>`;
    $('#selHG').onchange = e => { v.heatGroup = e.target.value; render(); };
    $('#selHA').onchange = e => { v.heatAxis = e.target.value; render(); };
    $('#selAl').onchange = e => { v.align = e.target.value; render(); };
    draw(P);
  }

  // ---------- tab: direction & space ----------
  function tabSpace(P) {
    const c = ctx(); const v = state.v;
    const files = state.res.perSample.filter(p => p.mode === 'dynamic');
    if (!files.some(f => f.file === v.mapFile)) v.mapFile = files[0].file;
    P.innerHTML = `<div class="panel">
      <div class="grid2">${card(CA.roseFig(c, state.res.cytonemes, 'Genotype', 'Angle_at_max', 'Direction of cytonemes at maximum length'), '', '0° = image right, counter-clockwise. Bars: % of cytonemes per 30° sector.')}
      <div>${statsBlockAngles(c)}</div></div>
      <div class="toolbar">${sel('selMap', 'Sample', files.map(f => `<option value="${esc(f.file)}" ${f.file === v.mapFile ? 'selected' : ''}>${esc(f.group)} · ${esc(f.sample)}</option>`).join(''))}</div>
      ${card(CA.mapFig(c, v.mapFile), '', 'Mean base position and tip at maximum length for every cytoneme, in image pixels.')}
    </div>`;
    $('#selMap').onchange = e => { v.mapFile = e.target.value; render(); };
    draw(P);
  }
  function statsBlockAngles(c) {
    let h = `<div class="scroll"><table class="stats"><thead><tr><th>Group</th><th>n</th><th>Mean direction</th><th>Concentration R</th></tr></thead><tbody>`;
    c.groups.forEach(g => {
      const a = state.res.cytonemes.filter(r => r.Genotype === g && Number.isFinite(r.Angle_at_max)).map(r => r.Angle_at_max);
      let x = 0, y = 0; a.forEach(d => { x += Math.cos(d * Math.PI / 180); y += Math.sin(d * Math.PI / 180); });
      const R = a.length ? Math.hypot(x, y) / a.length : null;
      h += `<tr><td>${esc(g)}</td><td class="n">${a.length}</td><td class="n">${a.length ? fmt(CA.circMean(a)) + '°' : '–'}</td><td class="n">${R === null ? '–' : R.toFixed(2)}</td></tr>`;
    });
    return h + `</tbody></table></div><p class="note">R (mean resultant length) runs from 0 (directions spread evenly) to 1 (all cytonemes point the same way).</p>`;
  }

  // ---------- tab: static ----------
  function tabStatic(P) {
    const c = ctx(); const v = state.v; const rows = state.res.structures;
    const keys = CA.STATIC_PARAMS.filter(p => rows.some(r => Number.isFinite(r[p.key])));
    if (!keys.some(p => p.key === v.sparam)) v.sparam = 'Length';
    P.innerHTML = `<div class="panel">
      <div class="toolbar">${sel('selSP', 'Parameter', opt(keys.filter(p => p.key !== 'Angle'), v.sparam))}</div>
      <div class="grid2" style="align-items:start">${card(CA.violinFig(c, v.sparam, { static: true }), '', 'Marker shape = image (sample).')}<div>${statsBlock(rows, 'Group', v.sparam, c.sgroups)}</div></div>
      <div class="grid2">${card(CA.ecdfFig(c, rows, 'Group', v.sparam, 'Cumulative distribution'), '', '')}${card(CA.countFig(c), '', '')}
      ${rows.some(r => Number.isFinite(r.Angle)) ? card(CA.roseFig(c, rows, 'Group', 'Angle', 'Direction of structures'), '', '0° = image right, counter-clockwise.') : ''}</div>
    </div>`;
    $('#selSP').onchange = e => { v.sparam = e.target.value; render(); };
    draw(P);
  }

  // ---------- tables & export ----------
  const R_COLS = ['Genotype', 'Sample', 'CytonemeID', ...CA.PARAMS.map(p => p.key)];
  const EXTRA_COLS = [...CA.EXTRA.map(p => p.key), 'N_timepoints', 'Censored'];
  function csv(rows, cols) {
    const q = v => (v === null || v === undefined || (typeof v === 'number' && !Number.isFinite(v)) ? 'NA' : /[",\n]/.test(String(v)) ? `"${String(v).replace(/"/g, '""')}"` : String(v));
    return cols.join(',') + '\n' + rows.map(r => cols.map(k => q(r[k])).join(',')).join('\n') + '\n';
  }
  function statsRows(rows, gk, keys, level) {
    const out = [];
    const units = level === 'sample' ? [...new Set(rows.map(r => r[gk] + '\u0000' + r.Sample))] : [...new Set(rows.map(r => r[gk]))];
    for (const u of units) {
      const [g, s] = u.split('\u0000');
      const rs = rows.filter(r => r[gk] === g && (level !== 'sample' || r.Sample === s));
      for (const k of keys) { const d = CA.describe(rs.map(r => r[k])); out.push(Object.assign({ Group: g, Sample: s ?? 'all', Parameter: k }, d)); }
    }
    return out;
  }
  const STAT_COLS = ['Group', 'Sample', 'Parameter', 'n', 'mean', 'median', 'sd', 'sem', 'min', 'q1', 'q3', 'max'];
  function testsTable(rows, gk, keys, groups) {
    if (groups.length < 2) return [];
    const out = [];
    for (const k of keys) {
      const byG = groups.map(g => rows.filter(r => r[gk] === g).map(r => r[k]).filter(Number.isFinite));
      const means = groups.map(g => [...new Set(rows.filter(r => r[gk] === g).map(r => r.Sample))].map(s => CA.describe(rows.filter(r => r[gk] === g && r.Sample === s).map(r => r[k])).mean).filter(Number.isFinite));
      const t = groups.length === 2 ? CA.mannWhitney(byG[0], byG[1]) : CA.kruskal(byG);
      const w = groups.length === 2 ? CA.welch(means[0], means[1]) : null;
      out.push({ Parameter: k, test: t ? t.test : '–', p: t ? t.p : null, effect: t && t.delta !== undefined ? t.delta : null, welch_p: w ? w.p : null });
    }
    const adj = CA.bh(out.map(o => o.p)); out.forEach((o, i) => { o.p_BH = adj[i]; });
    return out;
  }
  function tabTables(P) {
    const c = ctx(); const r = state.res;
    const dyn = r.cytonemes.length, st = r.structures.length;
    const keys = ALLP().map(p => p.key);
    const tests = dyn ? testsTable(r.cytonemes, 'Genotype', keys, c.groups) : [];
    const P4 = p => (p === null || p === undefined ? '–' : `<span class="${p < 0.05 ? 'sig' : ''}">${p < 0.0001 ? '<0.0001' : p.toFixed(4)}</span>`);
    P.innerHTML = `<div class="panel">
      <div class="toolbar"><button class="primary" id="zipAll">Download everything (ZIP)</button>
        ${dyn ? '<button id="dlComb">Combine_ALLgroups.csv</button><button id="dlAll">All parameters.csv</button><button id="dlStats">Descriptive statistics.csv</button>' : ''}
        ${st ? '<button id="dlStatic">Static measurements.csv</button>' : ''}<span class="progress" id="zipProg"></span></div>
      <p class="note">The ZIP holds the same files as the R pipeline (Cyt_Para / Cyt_Stats per sample and group, Combine_ALLgroups), the extra parameters, the statistics, and every figure as PNG and SVG.</p>
      ${dyn ? `<h3>Overview</h3><div class="scroll"><table class="stats"><thead><tr><th>Group</th><th>Sample</th><th>Cytonemes</th><th>Frame interval</th><th>Movie length</th><th>Censored</th></tr></thead><tbody>
        ${r.perSample.filter(p => p.mode === 'dynamic').map(p => `<tr><td>${esc(p.group)}</td><td>${esc(p.sample)}</td><td class="n">${p.n}</td><td class="n">${fmt(p.frameInterval)} ${esc(state.s.uTime)}</td><td class="n">${fmt(p.duration)} ${esc(state.s.uTime)}</td><td class="n">${p.censored}</td></tr>`).join('')}
      </tbody></table></div>` : ''}
      ${tests.length ? `<h3>Group differences, all parameters</h3><div class="scroll"><table class="stats"><thead><tr><th>Parameter</th><th>Test (cytonemes)</th><th>p</th><th>p (BH across parameters)</th>${c.groups.length === 2 ? "<th>Cliff's δ</th><th>Welch p (sample means)</th>" : ''}</tr></thead><tbody>
        ${tests.map(t => `<tr><td>${esc(c.pinfo(t.Parameter).label)}</td><td>${t.test}</td><td class="n">${P4(t.p)}</td><td class="n">${P4(t.p_BH)}</td>${c.groups.length === 2 ? `<td class="n">${t.effect === null ? '–' : t.effect.toFixed(2)}</td><td class="n">${P4(t.welch_p)}</td>` : ''}</tr>`).join('')}
      </tbody></table></div>` : ''}
      ${dyn ? `<h3>Cytoneme parameters</h3><div class="scroll" style="max-height:520px;overflow:auto"><table class="stats"><thead><tr>${['Group', 'Sample', 'ID', ...CA.PARAMS.map(p => p.label), 'Censored'].map(h => `<th>${esc(h)}</th>`).join('')}</tr></thead><tbody>
        ${r.cytonemes.map(x => `<tr><td>${esc(x.Genotype)}</td><td>${esc(x.Sample)}</td><td>${esc(x.CytonemeID)}</td>${CA.PARAMS.map(p => `<td class="n">${fmt(x[p.key])}</td>`).join('')}<td>${x.Censored}</td></tr>`).join('')}
      </tbody></table></div>` : ''}
    </div>`;
    const dl = (name, text) => { const a = document.createElement('a'); a.href = URL.createObjectURL(new Blob([text], { type: 'text/csv' })); a.download = name; document.body.appendChild(a); a.click(); a.remove(); };
    if (dyn) {
      $('#dlComb').onclick = () => dl('Combine_ALLgroups.csv', csv(r.cytonemes, R_COLS));
      $('#dlAll').onclick = () => dl('All_parameters.csv', csv(r.cytonemes, [...R_COLS, ...EXTRA_COLS]));
      $('#dlStats').onclick = () => dl('Descriptive_statistics.csv', csv([...statsRows(r.cytonemes, 'Genotype', keys, 'group'), ...statsRows(r.cytonemes, 'Genotype', keys, 'sample')], STAT_COLS));
    }
    if (st) $('#dlStatic').onclick = () => dl('Static_measurements.csv', csv(r.structures, ['Group', 'Sample', 'File', 'CytonemeID', 'Length', 'Euclidean', 'Tortuosity', 'Angle']));
    $('#zipAll').onclick = zipAll;
  }

  function allFigures() {
    const c = ctx(); const r = state.res; const out = [];
    if (r.cytonemes.length) {
      ALLP().forEach(p => out.push(['Graphs/' + p.key, CA.violinFig(c, p.key)]));
      CA.PARAMS.forEach(p => { if (p.key !== 'Lifetime') out.push([`Graphs/${p.key} vs. Lifetime`, CA.scatterFig(c, 'Lifetime', p.key)]); });
      CA.PARAMS.forEach(p => { if (p.key !== 'Total_Displacement') out.push([`Graphs/${p.key} vs. Total displacement`, CA.scatterFig(c, 'Total_Displacement', p.key)]); });
      const use = 'pairwise'; const keys = CA.PARAMS.map(p => p.key);
      c.groups.forEach(g => {
        ['length', 'step', 'status'].forEach(k => ['abs', 'rel'].forEach(a => out.push([`${g}/${CA.heatFig(c, g, k, a).name}`, CA.heatFig(c, g, k, a)])));
        out.push([`${g}/CorPlot_combined_${g}`, CA.corrFig(c, r.cytonemes.filter(x => x.Genotype === g), keys, g, state.s.corrMethod, use)]);
        out.push([`${g}/transitions_${g}`, CA.transitionFig(c, g)]);
      });
      r.perSample.filter(p => p.mode === 'dynamic').forEach(p => {
        out.push([`${p.group}/CorPlot_${p.group}_Sample_${p.sample}`, CA.corrFig(c, r.cytonemes.filter(x => x.File === p.file), keys, `${p.group} sample ${p.sample}`, state.s.corrMethod, use)]);
        if (r.cytonemes.some(x => x.File === p.file && x.tip.x != null)) out.push([`${p.group}/map_${p.group}_Sample_${p.sample}`, CA.mapFig(c, p.file)]);
      });
      out.push(['Graphs/length_trajectories', CA.trajFig(c, 'start')], ['Graphs/length_aligned_at_max', CA.trajFig(c, 'peak')], ['Graphs/motion_time_budget', CA.stateBudgetFig(c)],
        ['Graphs/lifetime_survival', CA.survivalFig(c)], ['Graphs/cytonemes_present_over_time', CA.activityFig(c)]);
      if (r.cytonemes.some(x => Number.isFinite(x.Angle_at_max))) out.push(['Graphs/direction_rose', CA.roseFig(c, r.cytonemes, 'Genotype', 'Angle_at_max', 'Direction at maximum length')]);
    }
    if (r.structures.length) {
      CA.STATIC_PARAMS.filter(p => p.key !== 'Angle' && r.structures.some(x => Number.isFinite(x[p.key]))).forEach(p => out.push(['Static/' + p.key, CA.violinFig(c, p.key, { static: true })]));
      out.push(['Static/length_ecdf', CA.ecdfFig(c, r.structures, 'Group', 'Length', 'Cumulative distribution of length')], ['Static/count_per_image', CA.countFig(c)]);
    }
    return out;
  }
  async function zipAll() {
    const btn = $('#zipAll'); const prog = $('#zipProg'); btn.disabled = true;
    try {
      const zip = new JSZip(); const r = state.res; const keys = ALLP().map(p => p.key);
      if (r.cytonemes.length) {
        zip.file('Combine_ALLgroups.csv', csv(r.cytonemes, R_COLS));
        zip.file('All_parameters.csv', csv(r.cytonemes, [...R_COLS, ...EXTRA_COLS]));
        for (const g of state.groupOrder) {
          const gr = r.cytonemes.filter(x => x.Genotype === g); if (!gr.length) continue;
          zip.file(`${g}/Cyt_Para_combined_${g}.csv`, csv(gr, R_COLS));
          zip.file(`${g}/Cyt_Stats_combined_${g}.csv`, csv(statsRows(gr, 'Genotype', keys, 'group'), STAT_COLS));
          for (const p of r.perSample.filter(q => q.group === g && q.mode === 'dynamic')) {
            const sr = gr.filter(x => x.File === p.file);
            zip.file(`${g}/Cyt_Para_${g}_Sample_${p.sample}.csv`, csv(sr, R_COLS));
            zip.file(`${g}/Cyt_Stats_${g}_Sample_${p.sample}.csv`, csv(statsRows(sr, 'Genotype', keys, 'sample'), STAT_COLS));
          }
        }
        zip.file('Statistics_group_tests.csv', csv(testsTable(r.cytonemes, 'Genotype', keys, ctx().groups), ['Parameter', 'test', 'p', 'p_BH', 'effect', 'welch_p']));
      }
      if (r.structures.length) zip.file('Static_measurements.csv', csv(r.structures, ['Group', 'Sample', 'File', 'CytonemeID', 'Length', 'Euclidean', 'Tortuosity', 'Angle']));
      zip.file('Methods.txt', methodsText().replace(/<[^>]+>/g, ''));
      const figsAll = allFigures();
      for (let i = 0; i < figsAll.length; i++) {
        const [path, fig] = figsAll[i]; prog.textContent = `Rendering figure ${i + 1} of ${figsAll.length}…`;
        const sz = exportSize(fig); const layout = Object.assign({}, fig.layout, { width: sz.width, height: sz.height });
        const png = await Plotly.toImage({ data: fig.data, layout }, { format: 'png', width: sz.width, height: sz.height, scale: +state.style.exportScale || 3 });
        zip.file(path + '.png', png.split(',')[1], { base64: true });
        const svg = await Plotly.toImage({ data: fig.data, layout }, { format: 'svg', width: sz.width, height: sz.height });
        zip.file(path + '.svg', decodeURIComponent(svg.replace(/^data:image\/svg\+xml,/, '')));
      }
      prog.textContent = 'Compressing…';
      const blob = await zip.generateAsync({ type: 'blob' });
      const a = document.createElement('a'); a.href = URL.createObjectURL(blob); a.download = 'Cytoneme_analysis.zip'; document.body.appendChild(a); a.click(); a.remove();
      prog.textContent = `Done: ${figsAll.length} figures and tables.`;
    } catch (e) { prog.textContent = 'Export failed: ' + e.message; }
    btn.disabled = false;
  }

  // ---------- methods ----------
  function methodsText() {
    const s = state.s; const r = state.res; const nS = r.perSample.length; const nC = r.cytonemes.length;
    const thr = s.stallMode === 'relative' ? `a step was classified as forward (extension) when it exceeded ${s.factor} times the cytoneme's mean absolute step, as reverse (retraction) when it was below −${s.factor} times that value, and as stalled otherwise` : `steps with an absolute length change ≤ ${s.stallAbs} ${s.uLen} were classified as stalled, larger positive and negative steps as extension and retraction`;
    return `Cytonemes were traced manually from base to tip in every frame of maximum-intensity projections using the FIJI Cytoneme Analyzer (Barbosa and Kornberg, 2022). ${nC} cytonemes from ${nS} samples were analysed with the Cytoneme Dynamics Analyzer web application. For each cytoneme, the step size was the change in length between consecutive time points; ${thr}. Lifetime was the time between the first and the last tracked time point, and speeds were displacements divided by the time spent in the corresponding state. Groups were compared with two-sided Mann-Whitney U tests (Kruskal-Wallis for more than two groups, Benjamini-Hochberg correction for multiple comparisons) and, at the level of sample means, with Welch's t-test.`;
  }
  function tabMethods(P) {
    const c = ctx();
    P.innerHTML = `<div class="panel methods">
      <h3>Methods text for your paper</h3><p class="methodtext">${esc(methodsText())}</p>
      <h3>How the parameters are computed</h3>
      <p>For each cytoneme the trace lengths L<sub>1</sub>…L<sub>n</sub> at times t<sub>1</sub>…t<sub>n</sub> give steps s<sub>i</sub> = L<sub>i+1</sub> − L<sub>i</sub>. Each step is classified as FWD, REV or STALL with the stall threshold set on the left.</p>
      <div class="scroll"><table class="stats"><thead><tr><th>Parameter</th><th>Unit</th><th>Definition</th></tr></thead><tbody>
      ${[...CA.PARAMS, ...CA.EXTRA].map(p => `<tr><td><b>${esc(p.label)}</b><br><code>${p.key}</code></td><td>${esc(c.unitText(p.unit))}</td><td>${esc(p.desc)}</td></tr>`).join('')}
      </tbody></table></div>
      <h3>Notes on the calculation</h3>
      <ul>
        <li><b>Lifetime</b> is the time between the first and the last tracked time point of a cytoneme, including the zero-length points that mark its appearance and disappearance.</li>
        <li><b>Speeds</b> divide each displacement by the time actually spent in that motion state, so skipped frames are handled.</li>
        <li><b>Reused IDs.</b> When time jumps backwards within one ID, the trace is split into separate cytonemes. When the same frame was measured twice in a row, the later measurement is kept.</li>
        <li><b>Censoring.</b> Cytonemes already present in the first frame or still present in the last have unknown true lifetimes. They are flagged in the tables and shown as censored in the persistence plot.</li>
      </ul>
      <h3>Cite</h3>
      <p>Barbosa GO, Kornberg TB (2022). Protocol for ex vivo time lapse imaging of <i>Drosophila melanogaster</i> cytonemes. <i>STAR Protocols</i> 3, 101138. <a href="https://doi.org/10.1016/j.xpro.2022.101138">doi:10.1016/j.xpro.2022.101138</a></p>
    </div>`;
  }

  // ---------- events ----------
  document.addEventListener('click', e => {
    const t = e.target.closest('button'); if (!t) return;
    const d = t.dataset;
    if (d.tab) { state.tab = d.tab; render(); window.scrollTo({ top: Math.min(window.scrollY, $('main').offsetTop), behavior: 'smooth' }); }
    else if (d.rm) { state.files = state.files.filter(f => f.uid !== +d.rm); if (!state.files.length) state.example = false; syncGroups(); run(); }
    else if (d.up) { const i = +d.up; [state.groupOrder[i - 1], state.groupOrder[i]] = [state.groupOrder[i], state.groupOrder[i - 1]]; render(); }
    else if (d.down) { const i = +d.down; [state.groupOrder[i + 1], state.groupOrder[i]] = [state.groupOrder[i], state.groupOrder[i + 1]]; render(); }
    else if (d.png) download(d.png, 'png');
    else if (d.svg) download(d.svg, 'svg');
    else if (t.id === 'exBtn') loadExamples();
  });
  document.addEventListener('change', e => {
    const t = e.target; const d = t.dataset;
    if (d.inc) { state.files.find(f => f.uid === +d.inc).include = t.checked; run(); }
    else if (d.grp) { const f = state.files.find(x => x.uid === +d.grp); f.group = t.value.trim() || f.group; syncGroups(); run(); }
    else if (d.smp) { state.files.find(x => x.uid === +d.smp).sample = t.value.trim(); run(); }
  });
  $('#fileIn').addEventListener('change', e => { readFileList([...e.target.files]); e.target.value = ''; });
  $('#dirIn').addEventListener('change', e => { readFileList([...e.target.files]); e.target.value = ''; });
  const drop = $('#drop');
  ['dragenter', 'dragover'].forEach(ev => drop.addEventListener(ev, e => { e.preventDefault(); drop.classList.add('over'); }));
  ['dragleave', 'drop'].forEach(ev => drop.addEventListener(ev, () => drop.classList.remove('over')));
  drop.addEventListener('drop', async e => {
    e.preventDefault();
    const out = []; const its = [...(e.dataTransfer.items || [])];
    if (its.length && its[0].webkitGetAsEntry) { for (const it of its) { const en = it.webkitGetAsEntry(); if (en) await walkEntry(en, '', out); } }
    else out.push(...e.dataTransfer.files);
    readFileList(out);
  });
  const setS = (k, v, rerun = true) => { state.s[k] = v; saveSettings(); syncSettingsUI(); rerun ? run() : render(); };
  document.querySelectorAll('input[name=stallMode]').forEach(el => el.addEventListener('change', () => setS('stallMode', el.value)));
  $('#factor').addEventListener('input', e => { $('#factorOut').textContent = (+e.target.value).toFixed(2); });
  $('#factor').addEventListener('change', e => setS('factor', +e.target.value));
  $('#stallAbs').addEventListener('change', e => setS('stallAbs', Math.max(0, +e.target.value || 0)));
  $('#uLen').addEventListener('change', e => setS('uLen', e.target.value.trim() || 'µm', false));
  $('#uTime').addEventListener('change', e => setS('uTime', e.target.value.trim() || 'min', false));
  // ---------- graph style controls ----------
  function syncStyleUI() {
    const st = state.style; const T = theme();
    document.querySelectorAll('[data-st]').forEach(el => {
      const k = el.dataset.st; if (el.type === 'checkbox') el.checked = !!st[k]; else el.value = st[k];
    });
    document.querySelectorAll('[data-out]').forEach(o => { o.textContent = st[o.dataset.out]; });
    document.querySelectorAll('[data-status]').forEach(el => { el.value = (st.status && st.status[el.dataset.status]) || T[el.dataset.status]; });
    const w = +st.exportWidth || 900, sc = +st.exportScale || 3;
    $('#dpiHint').textContent = `PNG files are ${w * sc} px wide: about ${Math.round(w * sc / 6.85)} dpi at full page width (17.4 cm) or ${Math.round(w * sc / 3.35)} dpi in one column (8.5 cm).`;
  }
  const restyle = () => { saveStyle(); syncStyleUI(); render(); };
  document.addEventListener('input', e => {
    const el = e.target; if (!el.dataset || !el.dataset.st || el.type !== 'range') return;
    const o = document.querySelector(`[data-out="${el.dataset.st}"]`); if (o) o.textContent = el.value;
  });
  document.addEventListener('change', e => {
    const el = e.target; const d = el.dataset || {};
    if (d.st) { state.style[d.st] = el.type === 'checkbox' ? el.checked : (el.type === 'range' || el.type === 'number') ? +el.value : el.value; restyle(); }
    else if (d.status) { state.style.status = Object.assign({}, state.style.status, { [d.status]: el.value }); restyle(); }
    else if (d.gcolor !== undefined) { state.style.custom = Object.assign({}, state.style.custom, { [d.gcolor]: el.value }); restyle(); }
  });
  $('#resetStyle').addEventListener('click', () => { state.style = JSON.parse(JSON.stringify(CA.STYLE_DEFAULTS)); restyle(); });
  $('#corrMethod').addEventListener('change', e => setS('corrMethod', e.target.value, false));
  // redraw figures when the theme changes
  const mq = window.matchMedia('(prefers-color-scheme: dark)');
  const rethemed = () => { syncStyleUI(); if (state.res) render(); };
  mq.addEventListener && mq.addEventListener('change', rethemed);
  new MutationObserver(rethemed).observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });

  CA.app = { state, allFigures, exportSize };
  syncSettingsUI();
  syncStyleUI();
  loadExamples();
}
