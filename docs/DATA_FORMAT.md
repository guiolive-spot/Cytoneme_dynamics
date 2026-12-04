# Cytoneme Analyzer data format (v2)

The FIJI plugin writes this format and the web app reads it. The web app also still
reads the **legacy** files written by the original `Cytoneme.ijm` macro (see below).

## File naming

`<Group>_Sample_<N>.csv`, for example `Wild type_Sample_1.csv`.
The web app uses the `Group` and `Sample` columns when present and falls back
to parsing the file name.

## v2 columns (comma-separated, UTF-8, header row, one row per traced line)

| Column        | Type    | Meaning |
|---------------|---------|---------|
| Group         | text    | Experimental group (genotype / treatment) |
| Sample        | text    | Sample identifier, e.g. `1` |
| Image         | text    | Title of the image that was measured |
| Mode          | text    | `dynamic` (time lapse) or `static` (single image) |
| CytonemeID    | text    | Identifier of the structure, e.g. `C001`. In dynamic mode the same ID is used in every frame of one cytoneme |
| Frame         | integer | 1-based frame (time point) the trace was drawn on |
| Time          | number  | `(Frame - 1) * FrameInterval` |
| TimeUnit      | text    | `sec`, `min` or `h` |
| Xi, Yi        | number  | Base (first point of the trace), **pixels** |
| Xf, Yf        | number  | Tip (last point of the trace), **pixels** |
| Length        | number  | Path length of the trace, calibrated units. `0` = structure absent / not yet extended (point click) |
| Euclidean     | number  | Straight-line base-to-tip distance, calibrated |
| Tortuosity    | number  | `Length / Euclidean` (1 = straight). Empty when Length is 0 |
| Angle         | number  | Direction base → tip in degrees, 0 = +x (right), counter-clockwise with y pointing up, range (-180, 180]. Empty when Length is 0 |
| MeanIntensity | number  | Mean pixel value along the trace (current channel) |
| Channel       | integer | 1-based channel the trace was drawn on |
| PixelSize     | number  | Calibrated size of one pixel |
| Unit          | text    | Spatial unit, e.g. `um` |
| Note          | text    | Free text (optional) |

## Legacy format (original macro)

Tab-separated (with padding spaces), header `ID Xi Yi Xf Yf Time Length`
for the dynamic tool, and `ID Xi Yi Xf Yf Length` for the static tool.
File names follow the same `<Group>_Sample_<N>` pattern, sometimes with no extension or `.txt`.
