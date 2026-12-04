// Checks that "Original script" mode reproduces the published R pipeline exactly.
// Reference: Combine_ALLgroups produced by Cytoneme_filipodia_dynamics_pipeline_ALLinONE.R
// on Experiment_data_sample with FACTOR_STALL = 0.5.   Run: node webapp/tests/r_parity.test.js
const fs = require('fs'), path = require('path');
const CA = require('../js/parse.js'); require('../js/analysis.js');
const D = path.join(__dirname, '../../Experiment_data_sample');
const samples = [];
for (const g of fs.readdirSync(D)) for (const f of fs.readdirSync(path.join(D, g))) {
  const s = CA.parseFile(fs.readFileSync(path.join(D, g, f), 'utf8'), f, g); s.sample = f; samples.push(s);
}
const res = CA.analyze(samples, { mode: 'original', factor: 0.5 });
const R = fs.readFileSync(path.join(__dirname, 'fixtures/R_Combine_ALLgroups.csv'), 'utf8').trim().split('\n');
const hdr = R[0].split(','); const js = new Map(res.cytonemes.map(c => [`${c.Genotype}|${c.Sample}|${c.CytonemeID}`, c]));
let n = 0; const bad = [];
for (const line of R.slice(1)) {
  const v = line.split(','); const c = js.get(`${v[0]}|${v[1]}|${v[2]}`);
  if (!c) { bad.push('missing ' + v.slice(0, 3)); continue; }
  for (let i = 3; i < hdr.length; i++) {
    const r = v[i] === 'NA' ? null : Number(v[i]), j = c[hdr[i]];
    if (r === null || j === null) { if (r !== j) bad.push(`${v[2]} ${hdr[i]}: R ${v[i]} JS ${j}`); continue; }
    n++; if (Math.abs(r - j) > 1e-9 * Math.max(1, Math.abs(r))) bad.push(`${v[2]} ${hdr[i]}: R ${r} JS ${j}`);
  }
}
if (res.cytonemes.length !== R.length - 1) bad.push(`count: R ${R.length - 1}, JS ${res.cytonemes.length}`);
console.log(`${n} values compared, ${bad.length} mismatches`); if (bad.length) { console.log(bad.slice(0, 20).join('\n')); process.exit(1); }
