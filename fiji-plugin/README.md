# Cytoneme Analyzer (Fiji / ImageJ plugin)

Cytoneme Analyzer is a Java plugin for manually tracing cytonemes and filopodia in time-lapse movies and static
images. It replaces the `Cytoneme.ijm` macro toolset of the original Cytoneme Analysis tool
(https://github.com/gbarbosabio/Cytoneme_dynamics, Barbosa & Kornberg 2022, https://doi.org/10.1016/j.xpro.2022.101138): you get one control panel, a measurement table you
can edit, and automatic saving. The output is the v2 CSV described in [`../docs/DATA_FORMAT.md`](../docs/DATA_FORMAT.md).

![Control panel next to the sample movie](docs/screenshot.png)

## Installation

1. Download [`dist/Cytoneme_Analyzer-2.0.0.jar`](dist/Cytoneme_Analyzer-2.0.0.jar), or build it (see [Building](#building)).
2. Copy the jar into `Fiji.app/plugins/`. Plain ImageJ 1.x works too: use `ImageJ/plugins/`.
3. Restart Fiji.
4. The commands appear under **Plugins > Cytoneme Analyzer**:
   * **Cytoneme Analyzer**: opens the control panel for the active image
   * **Load session...**: opens the panel and resumes a saved session
   * **Import legacy macro file...**: converts a file written by the old macro
   * **About / Help**

You don't need to install anything into `macros/toolsets`. The plugin works with ImageJ 1.54f and with older
Fijis running Java 8 or later.

## Usage

1. **Open the movie.** Next to the image name, the panel shows its dimensions.
   * If the image has Z slices *and* time points, click **Max-project Z (per time point)**. This makes a
     maximum projection for each time point and switches the panel to it. The measurement files are still
     saved next to the original image. You no longer have to make the projection by hand.
   * If a plain stack's slices are really time points, click **Treat slices as frames**. This turns Z into T.
2. **Open the panel** with *Plugins > Cytoneme Analyzer > Cytoneme Analyzer*. The fields are filled in from the image:
   * **Group** and **Sample** come from a title like `Wild type_Sample_1.tif`, or else from the image name.
   * **Frame interval + unit** (sec/min/h) and **Pixel size + unit** come from *Image > Properties*.
     If you change them here, they are written back to the image calibration, and any rows you already
     recorded are updated (Time is recomputed, lengths are rescaled).
   * **Mode**: *Dynamic* for a time-lapse, *Static* for a single image.
   If a session file already exists for the image, the plugin asks whether to resume it.
3. **Choose a line tool** in the ImageJ toolbar. Freehand line is recommended; segmented line and straight
   line also work.
4. **Trace from base to tip.** When you release the mouse, the trace is recorded: a row is added to the
   table, the trace goes into the overlay and the selection is cleared. In Dynamic mode the movie also moves
   one frame forward. Follow the same cytoneme through the movie this way.
   * Segmented lines are recorded when you finish them (double-click).
   * To record **absent** (before the cytoneme appears or after it retracts), **click once** at its base.
     This records Length 0 at that point. *Absent (0)* does the same at the base of the current cytoneme
     on the nearest traced frame.
   * If you turn off *Record on mouse release*, draw or adjust the line and then press **Enter** or click
     *Record*.
5. **Next cytoneme:** press **c** in the image window, or click *New cytoneme*. IDs are sequential
   (`C001`, `C002`, ...) and never collide.
   **Going back to an earlier cytoneme:** select one of its rows and click *Continue selected*. The movie
   jumps to the frame after its last trace.
6. **Static mode:** each trace gets a new ID automatically. Frame is the current position and Time is 0.
7. **Fix mistakes:**
   * Click a row to jump to its frame. The trace is highlighted with a thick line.
   * *Delete selected* removes rows. *Undo* reverts the last change (record, replace, delete, note or
     settings).
   * If you trace the current cytoneme twice on one frame, the plugin asks to **replace** the earlier trace.
     This prevents the duplicate time points that the old R pipeline silently dropped.
   * You can edit the *Note* column directly in the table.
8. **Overlay options:**
   * Traces on the displayed frame are drawn in a fixed colour per ID, with small ID labels.
   * *Ghost of previous frame* draws the current cytoneme's previous trace as a faint dashed line, which
     helps you follow the same structure.
   * *Show all frames* shows every trace at once.
9. **Done.** Close the panel. Everything is already saved.

### Keyboard shortcuts (with the image window focused)

| Key | Action |
|-----|--------|
| `c` | New cytoneme ID. The key is not passed on to ImageJ shortcuts. |
| `Enter` | Record the current selection. It also finishes a segmented line that is still being drawn. |
| `<` / `>`, mouse wheel | Previous / next frame (standard ImageJ) |
| `Alt+N`, `Alt+R`, `Alt+U` | New cytoneme / Record / Undo (when the panel is focused) |

Every other key goes to ImageJ as usual.

## Output files

The plugin saves after every change. The files go into the image's folder (or the original image's folder
when you trace on a projection). If the image has never been saved, the plugin asks for a folder once.

| File | Contents |
|------|----------|
| `<Group>_Sample_<N>.csv` | v2 table ([DATA_FORMAT.md](../docs/DATA_FORMAT.md)): `Group, Sample, Image, Mode, CytonemeID, Frame, Time, TimeUnit, Xi, Yi, Xf, Yf, Length, Euclidean, Tortuosity, Angle, MeanIntensity, Channel, PixelSize, Unit, Note` |
| `<Group>_Sample_<N>_rois.zip` | Every trace as an ImageJ ROI named `C001-f0007` (ID and frame). Opens in the ROI Manager. |
| *Export legacy...* → `<Group>_Sample_<N>_legacy.txt` | The old tab-separated `ID Xi Yi Xf Yf Time Length` format (`ID Xi Yi Xf Yf Length` in static mode), for the original R script. |

What the measurements mean:

* **Length** is the calibrated path length, using ImageJ's `Roi.getLength()` with the image calibration.
  This is the same number the old macro logged (`getValue("Length")`). ImageJ already applies a light 3-point
  smoothing to freehand-line lengths.
* Hand jitter still makes freehand traces slightly longer than the real structure. **Smooth freehand
  traces (spline fit)** removes the jitter before measuring. It resamples the path at 1 px, applies a 5 px
  moving average and fits a spline through anchors 5 px apart. The base and tip stay where you put them.
  The option is **off by default** so that results can be compared with data from the old macro. Use the
  same setting for every sample in an experiment.
* **Euclidean** is the straight base-to-tip distance. **Tortuosity** = Length / Euclidean. Both
  Tortuosity and Angle are left empty when Length is 0.
* **Angle** is the direction from base to tip in degrees: 0 points right (+x), angles increase
  counter-clockwise with y pointing up, and the range is (-180, 180]. The image y axis points down, and
  the plugin takes care of the sign.
* **MeanIntensity** is the mean of bilinearly interpolated pixel values, sampled every pixel along the
  trace, on the channel you traced on. **Channel** records that channel.
* **Xi/Yi/Xf/Yf** are in pixels. For a single-click (absent) row, base = tip = the clicked point.

Changing Group or Sample changes the file name, so the next save writes a new file. The old file is kept.

## Resuming and importing

* **Load session...** opens a v2 CSV, plus the `_rois.zip` next to it if there is one. It restores the
  rows, the overlay, the settings and the ID counter, so the next new ID follows the highest existing one.
  Rows without a stored ROI are drawn as straight base-tip lines.
* **Import legacy...** reads a file written by the old macro. The plugin converts Time to Frame using the
  image's frame interval. If the image has no frame interval, the plugin uses the smallest step between
  the Time values in the file. Legacy numeric IDs are kept. In static legacy files, all rows had the image
  title as their ID, so they get `C001`, `C002`, ... instead. Importing replaces the current session (you
  are asked first) and immediately writes a v2 CSV.

## Differences from the old macro

| Old `Cytoneme.ijm` | Cytoneme Analyzer |
|--------------------|-------------------|
| Random 5-digit IDs that could collide | Sequential `C001, C002, ...` that never collide; you can continue an old ID |
| Data in a free-text window; deleting a wrong row meant editing text | Table with row selection, *Delete*, *Undo* and editable notes |
| Closing the ID window broke the session | No auxiliary windows; the panel can be closed and reopened |
| Measuring a cytoneme twice on one frame silently corrupted the data downstream | Asks to replace the earlier trace |
| Data saved only at the very end (`waitForUser` → OK) | Saved after every change, and a session can be resumed |
| Install into `macros/toolsets` and pick the toolset | Drop one jar into `plugins/` |
| You had to make the max Z-projection by hand | Built-in *Max-project Z (per time point)* and *Treat slices as frames* |
| Only `ID Xi Yi Xf Yf Time Length` | Adds Euclidean, Tortuosity, Angle, MeanIntensity, Channel, metadata; legacy export still available |
| Custom freehand drawing loop | Standard ImageJ freehand, segmented and straight line tools |

## Building

Requirements: JDK 8 or later (tested with JDK 21) and Maven 3. All dependencies come from Maven Central:
`net.imagej:ij:1.54f` (scope `provided`) and JUnit 4.

```bash
cd fiji-plugin
mvn package            # compiles with --release 8, runs the unit tests
# -> target/Cytoneme_Analyzer-2.0.0.jar
```

The unit tests (`src/test/java`) cover:

* the geometry: length, Euclidean, tortuosity, angle convention, time, resampling and smoothing
* measurements on real ImageJ ROIs (headless)
* the session model: sequential IDs, replacing a duplicate frame, delete/undo, settings changes
* CSV write/read round trip, including quoting of names with spaces, commas, quotes and newlines
* legacy import of the sample files in `../Experiment_data_sample`
* the ROI zip round trip
* hyperstack navigation and the projection helpers

### GUI smoke test (optional)

```bash
mvn package -DskipTests
tools/smoke/run-smoke.sh            # needs xvfb-run; uses ../Image_sample/Wild type_Sample_1.tif
```

The script installs the jar into a temporary `plugins/` folder and checks the menu entries and the help
window. It then opens the sample movie and records traces in two ways:

* through the plugin's record API
* with real mouse drags and clicks from `java.awt.Robot`: freehand drag, single click, straight line,
  segmented line with double-click, and the `c` and `Enter` keys

It checks the table rows, frame advance, the overlay, the autosaved CSV and zip, delete/undo, static mode,
loading the session again, the hyperstack projection and *Treat slices as frames*. Finally it writes
`docs/screenshot.png`. All files are written to a temporary folder, never next to the sample image.

## Code layout

```
src/main/java/cytoneme/analyzer/
  CytonemeAnalyzerPlugin.java   menu entry point (plugins.config)
  model/    Trace, Measurement, SessionSettings, CytonemeSession (IDs, rows, undo), TraceGeometry
  measure/  TraceMeasurer      ROI -> Measurement (length, intensity, smoothing)
  io/       CsvIO (v2), LegacyIO (macro format), RoiZipIO (RoiManager zip)
  image/    ImageNav (frame/channel across stacks and hyperstacks), ImagePrep (projection, Z<->T)
  gui/      AnalyzerPanel (Swing panel + ImageJ listeners), OverlayBuilder, IdColors, HelpDialog
```

The model and IO classes have no GUI code. They are covered by the unit tests.

## Citation

If you use this tool, please cite:

Barbosa, G.O. & Kornberg, T.B. (2022). Protocol for ex vivo time lapse imaging of *Drosophila melanogaster* cytonemes. *STAR Protocols* 3, 101138.
<https://doi.org/10.1016/j.xpro.2022.101138>
