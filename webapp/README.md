# Cytoneme Dynamics Analyzer (web app)

A static web page that replaces the RStudio step of the protocol. Drop the measurement files from the
FIJI **Cytoneme Analyzer** plugin, or the `Group_Sample_N` files of the original `Cytoneme.ijm` macro, and get
the cytoneme parameters, statistics and figures. Everything runs in the browser: files are never uploaded,
so there is no server to maintain and no data-privacy question.

## What you get

| Tab | Contents |
|-----|----------|
| Compare groups | Violin + box + points for any parameter, sample means overlaid (SuperPlot style), Mann-Whitney / Kruskal-Wallis on cytonemes and Welch's t on sample means, Cliff's δ; small multiples of every parameter |
| Relationships | Any parameter against any other with a LOESS fit per group (the R "vs. Lifetime" and "vs. Total displacement" plots); correlation matrix for all cytonemes, a group or one sample (the R corrplots) |
| Dynamics | Length, step and motion-status heatmaps per group, rows clustered, movie or aligned time (the six R heatmaps); next-step transition probabilities; length trajectories with mean ± 95% CI aligned at first trace or at maximum length; time budget per motion state; Kaplan-Meier persistence curve with censoring; cytonemes present over time |
| Direction & space | Rose diagram of cytoneme direction at maximum length, mean direction and concentration; map of bases and tips per sample |
| Static images | For files from the plugin's static mode: length / tortuosity distributions, cumulative distributions, counts per image, direction |
| Tables & export | Per-sample overview, tests for every parameter with Benjamini-Hochberg correction, the parameter table, CSV downloads and a ZIP with the same files as the R pipeline (`Cyt_Para_*`, `Cyt_Stats_*`, `Combine_ALLgroups`) plus every figure as PNG and SVG |
| Methods | Parameter definitions, a methods paragraph filled in with your settings, citation |

Group and sample come from the file (plugin v2), from the folder name (when the files sit in one folder per
group, as the R script required), or from the `Group_Sample_N` file name. Every group and sample can be
edited and reordered in the page; there is no `Group_order` to type.

## Graph style

The **Graph style** panel changes every figure, on screen and in the PNG/SVG/ZIP downloads:

* **Colours:**
  * group palette: Distinct (colour-blind checked), Okabe-Ito (colour-blind safe), Tableau, Viridis (as in the paper), Pastel or Greyscale
  * a colour picker for each group (the square next to its name)
  * the heatmap and map colour scale: Viridis, Purple to yellow (as in the paper), Cividis (colour-blind safe), Magma, Plasma, Inferno, Blues or Greys
  * the colours of the extending, stalled and retracting states
* **Points:** size, opacity, horizontal spread and outline.
* **Group comparison plots:** show or hide the violin, box plot, individual points and sample means, and set the fill opacity.
* **Lines:** line width, opacity of the individual cytoneme lines, and LOESS fit lines on or off.
* **Text and background:**
  * font and font size
  * figure titles, grid lines and axis lines on or off
  * background: match the page, white for publication, or transparent for slides
* **Export size:** width and height in pixels, and the PNG resolution multiplier, with the resulting dpi
  shown for one- and two-column figures.

Choices are remembered in the browser. *Reset graph style* restores the defaults.

## Calculation

For each cytoneme, the step size is the change in length between consecutive time points. Each step is
classified as extension (FWD), retraction (REV) or stall, using either a threshold relative to the
cytoneme's mean step (`FACTOR_STALL`, default 0.5) or a fixed length.

* **Lifetime** is the time between the first and the last tracked time point.
* **Speeds** divide each displacement by the time actually spent in that motion state, so skipped frames are
  handled.
* **Reused IDs** (possible with the macro's random IDs) are split into separate cytonemes where time jumps
  backwards. If the same frame was measured twice in a row, the later measurement is kept.
* **Heatmaps** are drawn per group.
* **Censored cytonemes**, already present in the first frame or still present in the last, are flagged.

## Run it

Open `index.html` through any static web server, for example:

```bash
cd webapp && python3 -m http.server 8000
```

then browse to http://localhost:8000. Opening the file directly (`file://`) also works, except for the
built-in example data, which browsers block from `file://` pages. Plotly 2.35.2, jStat 1.9.6 and JSZip 3.10.1 are bundled in
`vendor/` (with their licenses), so the app needs no external server and also works offline.

### Online

The app is published with GitHub Pages at https://guiolive-spot.github.io/Cytoneme_dynamics/ (the root
`index.html` forwards to `webapp/`). Pages is set to **Deploy from a branch**, `main`, `/ (root)`.

## Origin and citation

This app replaces the R/RStudio pipeline of the original Cytoneme Analysis tool
(https://github.com/gbarbosabio/Cytoneme_dynamics), published with Barbosa & Kornberg (2022), *STAR Protocols*
3, 101138, https://doi.org/10.1016/j.xpro.2022.101138. Please cite that paper when you use it.

## Files

```
index.html        page and styles
js/parse.js       reads plugin v2 CSVs and legacy macro files
js/analysis.js    per-cytoneme parameters (both modes)
js/stats.js       descriptive stats, correlation, Mann-Whitney, Kruskal-Wallis, Welch, BH, LOESS, clustering
js/plots.js       figure builders (Plotly), shared by screen and export
js/app.js         interface
vendor/           Plotly, jStat, JSZip (pinned versions, MIT licensed) bundled so no CDN is needed
examples/         the four example files from Experiment_data_sample
tests/            checks against R (see below)
```

## Tests

```bash
node webapp/tests/r_parity.test.js
```

This developer check confirms that the core step and displacement calculations agree with the 2022 R
pipeline on the example data. It uses an internal compatibility setting that is not offered in the app.

`tests/stats_vs_R.js` prints the statistics for fixed inputs. The expected R values are listed at the end of
the file: exact and tie-corrected Mann-Whitney, Kruskal-Wallis, Welch's t and LOESS all agree with R.
