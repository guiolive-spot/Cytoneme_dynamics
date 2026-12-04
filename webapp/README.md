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

## Calculation modes

* **Original script** reproduces `Cytoneme_filipodia_dynamics_pipeline_ALLinONE.R` exactly. On the example data,
  all 1,119 values of `Combine_ALLgroups` are identical (`tests/r_parity.test.js`).
* **Corrected** (default) fixes the following in the R script:
  * `Lifetime` was `max(Time)`, the time the cytoneme disappears counted from the start of the movie, not how
    long it lived. A cytoneme traced from 8.4 to 17.85 min got 17.85 min instead of 9.45 min. `Average_speed`
    inherits this.
  * State speeds were divided by `(number of steps + 1) × frame interval`. They are now divided by the time
    actually spent in that state, which also handles skipped frames.
  * Cytonemes that share a random ID (one in the example data, ID 66418) were silently dropped. They are now
    split where time jumps backwards. If the same frame was measured twice in a row, the later measurement
    is kept.
  * The heatmaps of the second and later groups also contained the cytonemes of earlier groups. Each group
    now has its own heatmap.
  * Cytonemes already present in the first frame or still present in the last are flagged as censored.

The stall threshold can be the original relative one (`FACTOR_STALL` × the cytoneme's mean |step|) or a
fixed length.

## Run it

Open `index.html` through any static web server, for example:

```bash
cd webapp && python3 -m http.server 8000
```

then browse to http://localhost:8000. Opening the file directly (`file://`) also works, except for the
built-in example data, which browsers block from `file://` pages. Plotly, jStat and JSZip are loaded from
cdnjs, so an internet connection is needed.

### Publish on GitHub Pages

In the repository settings choose **Pages → Deploy from a branch**, select the branch and the `/ (root)`
folder. The app is then at `https://<user>.github.io/Cytoneme_dynamics/webapp/`.

## Files

```
index.html        page and styles
js/parse.js       reads plugin v2 CSVs and legacy macro files
js/analysis.js    per-cytoneme parameters (both modes)
js/stats.js       descriptive stats, correlation, Mann-Whitney, Kruskal-Wallis, Welch, BH, LOESS, clustering
js/plots.js       figure builders (Plotly), shared by screen and export
js/app.js         interface
examples/         the four example files from Experiment_data_sample
tests/            checks against R (see below)
```

## Tests

```bash
node webapp/tests/r_parity.test.js     # original mode vs the R output on the example data
```

`tests/stats_vs_R.js` prints the statistics for fixed inputs. The expected R values are listed at the end of
the file: exact and tie-corrected Mann-Whitney, Kruskal-Wallis, Welch's t and LOESS all agree with R.
