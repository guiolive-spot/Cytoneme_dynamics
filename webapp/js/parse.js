/* Cytoneme Dynamics Analyzer - file parsing.
 * Reads the v2 CSV written by the FIJI plugin and the legacy tab-separated
 * files written by the original Cytoneme.ijm macro. Works in the browser
 * (window.CA) and in Node (module.exports) so it can be tested. */
(function (root) {
  'use strict';
  const CA = root.CA || (root.CA = {});

  function splitLine(line, delim) {
    if (delim === '\t') return line.split('\t').map(s => s.trim());
    const out = []; let cur = ''; let q = false;
    for (let i = 0; i < line.length; i++) {
      const c = line[i];
      if (q) {
        if (c === '"') { if (line[i + 1] === '"') { cur += '"'; i++; } else q = false; }
        else cur += c;
      } else if (c === '"') q = true;
      else if (c === delim) { out.push(cur.trim()); cur = ''; }
      else cur += c;
    }
    out.push(cur.trim());
    return out;
  }

  function num(v) {
    if (v === undefined || v === null) return null;
    const s = String(v).trim();
    if (s === '' || /^(na|nan|null)$/i.test(s)) return null;
    const x = Number(s);
    return Number.isFinite(x) ? x : null;
  }

  /** Guess group and sample from a file name like "Wild type_Sample_1.csv". */
  function nameInfo(fileName, folder) {
    const base = fileName.replace(/^.*[\\/]/, '').replace(/(\.(csv|txt|tsv|xls))+$/i, '');
    const m = base.match(/^(.*?)[ _-]*Sample[ _-]*(.+)$/i);
    if (m && m[1]) return { group: folder || m[1].trim(), sample: m[2].trim(), base };
    return { group: folder || base, sample: base, base };
  }

  const ALIASES = {
    id: ['cytonemeid', 'id', 'track', 'trackid'],
    time: ['time'], frame: ['frame'], length: ['length'],
    xi: ['xi'], yi: ['yi'], xf: ['xf'], yf: ['yf'],
    group: ['group'], sample: ['sample'], mode: ['mode'], image: ['image'],
    euclid: ['euclidean'], tort: ['tortuosity'], angle: ['angle'],
    intensity: ['meanintensity'], channel: ['channel'],
    timeUnit: ['timeunit'], unit: ['unit', 'lengthunit'], pixelSize: ['pixelsize'],
  };

  /**
   * Parse one file's text. Returns
   * { name, base, group, sample, format, mode, rows[], timeUnit, unit, warnings[] }
   * Each row: { id, frame, time, xi, yi, xf, yf, length, euclid, tort, angle, intensity }
   */
  function parseFile(text, fileName, folder) {
    const warnings = [];
    const lines = text.replace(/^﻿/, '').split(/\r?\n/).filter(l => l.trim() !== '');
    if (!lines.length) throw new Error('The file is empty.');
    const delim = lines[0].includes('\t') ? '\t' : (lines[0].includes(',') ? ',' : (lines[0].includes(';') ? ';' : '\t'));
    const header = splitLine(lines[0], delim).map(h => h.toLowerCase().replace(/[^a-z0-9]/g, ''));
    const col = {};
    for (const k in ALIASES) {
      const i = header.findIndex(h => ALIASES[k].includes(h));
      if (i >= 0) col[k] = i;
    }
    if (col.id === undefined || col.length === undefined) {
      throw new Error('Could not find the ID and Length columns. Expected the Cytoneme Analyzer CSV or the original macro output (ID, Xi, Yi, Xf, Yf, Time, Length).');
    }
    const isV2 = col.group !== undefined && header.includes('cytonemeid');
    const info = nameInfo(fileName, folder);
    const rows = [];
    let group = null, sample = null, mode = null, timeUnit = null, unit = null;
    for (let li = 1; li < lines.length; li++) {
      const f = splitLine(lines[li], delim);
      const g = k => (col[k] === undefined ? undefined : f[col[k]]);
      const id = (g('id') || '').trim();
      if (!id) continue;
      const r = {
        id,
        frame: num(g('frame')),
        time: num(g('time')),
        xi: num(g('xi')), yi: num(g('yi')), xf: num(g('xf')), yf: num(g('yf')),
        length: num(g('length')),
        euclid: num(g('euclid')), tort: num(g('tort')), angle: num(g('angle')),
        intensity: num(g('intensity')),
      };
      if (r.length === null) { warnings.push(`Row ${li + 1}: length is missing and was skipped.`); continue; }
      if (r.angle === null && r.length > 0 && r.xi !== null && r.xf !== null) {
        const dx = r.xf - r.xi, dy = r.yf - r.yi;
        if (dx || dy) r.angle = Math.atan2(-dy, dx) * 180 / Math.PI; // image y points down
      }
      rows.push(r);
      if (isV2) {
        group = group || g('group'); sample = sample || g('sample');
        mode = mode || (g('mode') || '').toLowerCase();
        timeUnit = timeUnit || g('timeUnit'); unit = unit || g('unit');
      }
    }
    if (!rows.length) throw new Error('No measurements found in the file.');
    const hasTime = rows.some(r => r.time !== null);
    if (!mode) mode = hasTime ? 'dynamic' : 'static';
    if (mode === 'dynamic' && !hasTime) {
      if (rows.some(r => r.frame !== null)) rows.forEach(r => { r.time = r.frame - 1; });
      else mode = 'static';
    }
    return {
      name: fileName.replace(/^.*[\\/]/, ''),
      base: info.base,
      group: (group || folder || info.group || 'Group').trim(),
      sample: String(sample || info.sample).trim(),
      format: isV2 ? 'v2' : 'legacy',
      mode,
      rows,
      timeUnit: timeUnit || null,
      unit: unit || null,
      warnings,
    };
  }

  CA.parseFile = parseFile;
  CA.nameInfo = nameInfo;
  CA.splitLine = splitLine;
  if (typeof module !== 'undefined' && module.exports) module.exports = CA;
})(typeof window !== 'undefined' ? window : globalThis);
