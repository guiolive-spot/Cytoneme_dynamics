package cytoneme.analyzer.measure;

import java.awt.Rectangle;

import cytoneme.analyzer.model.Measurement;
import cytoneme.analyzer.model.TraceGeometry;
import ij.ImagePlus;
import ij.gui.Line;
import ij.gui.PointRoi;
import ij.gui.PolygonRoi;
import ij.gui.Roi;
import ij.measure.Calibration;
import ij.process.FloatPolygon;
import ij.process.ImageProcessor;

/**
 * Turns an ImageJ line ROI into a {@link Measurement}.
 *
 * <ul>
 * <li>Length: {@link Roi#getLength()} evaluated with the image calibration -
 * the same value the original macro logged ({@code getValue("Length")}).
 * Note that ImageJ already applies a light 3-point running average to
 * freehand-line lengths.</li>
 * <li>With {@code smooth=true} freehand/segmented traces are replaced by a
 * spline fit through their vertices before measuring, which further removes
 * hand jitter (jitter otherwise inflates the path length).</li>
 * <li>Points, single clicks and zero-length lines give Length 0 ("absent").</li>
 * </ul>
 */
public final class TraceMeasurer {

	/** Moving-average window (px) used by the optional smoothing. */
	public static final int SMOOTH_WINDOW = 5;
	/** Spacing (px) of the spline anchor points used by the optional smoothing. */
	public static final double ANCHOR_SPACING = 5;

	private TraceMeasurer() {}

	/** Result: measurement plus the ROI that should be stored (spline-fitted copy if smoothing was applied). */
	public static class Result {
		public Measurement measurement;
		public Roi storedRoi;
	}

	/** True for ROI types the plugin can record. */
	public static boolean isRecordable(Roi roi) {
		return roi != null && (roi.isLine() || roi instanceof PointRoi);
	}

	public static Result measure(ImagePlus imp, Roi roi, boolean smooth) {
		Calibration cal = imp.getCalibration();
		double pw = cal.pixelWidth, ph = cal.pixelHeight;
		ImageProcessor ip = imp.getProcessor();
		Result res = new Result();
		Measurement m = new Measurement();
		res.measurement = m;

		if (roi == null || roi instanceof PointRoi || !roi.isLine()) {
			double[] p = anchor(roi);
			m.xi = m.xf = p[0];
			m.yi = m.yf = p[1];
			m.length = 0;
			m.meanIntensity = sample(ip, p[0], p[1]);
			TraceGeometry.completeDerived(m, pw, ph);
			res.storedRoi = new PointRoi(p[0], p[1]);
			return res;
		}

		Roi work = (Roi) roi.clone();
		float[] xs, ys;
		int n;
		if (work instanceof Line) {
			Line l = (Line) work;
			xs = new float[] {(float) l.x1d, (float) l.x2d};
			ys = new float[] {(float) l.y1d, (float) l.y2d};
			n = 2;
		} else {
			if (smooth && work instanceof PolygonRoi && work.getType() != Roi.ANGLE) {
				FloatPolygon raw = work.getFloatPolygon();
				if (raw.npoints >= 3) {
					float[][] a = TraceGeometry.smoothAnchors(raw.xpoints, raw.ypoints, raw.npoints,
							SMOOTH_WINDOW, ANCHOR_SPACING);
					PolygonRoi pl = new PolygonRoi(new FloatPolygon(a[0], a[1]), Roi.POLYLINE);
					if (a[0].length >= 3) pl.fitSpline();
					// keep the spline as plain vertices so the stored ROI is the smoothed path
					PolygonRoi smoothed = new PolygonRoi(pl.getFloatPolygon(), Roi.POLYLINE);
					smoothed.setName(roi.getName());
					work = smoothed;
				}
			}
			FloatPolygon fp = work.getFloatPolygon();
			xs = fp.xpoints;
			ys = fp.ypoints;
			n = fp.npoints;
		}
		if (n == 0) {
			Rectangle b = roi.getBounds();
			return measure(imp, new PointRoi(b.x, b.y), smooth);
		}
		m.xi = xs[0];
		m.yi = ys[0];
		m.xf = xs[n - 1];
		m.yf = ys[n - 1];

		work.setImage(imp);
		double len = work.getLength();
		work.setImage(null);
		if (Double.isNaN(len)) len = TraceGeometry.pathLength(xs, ys, n, pw, ph);
		m.length = len > 1e-9 ? len : 0;

		if (m.isAbsent()) {
			m.meanIntensity = sample(ip, m.xi, m.yi);
			TraceGeometry.completeDerived(m, pw, ph);
			res.storedRoi = new PointRoi(m.xi, m.yi);
			return res;
		}
		m.meanIntensity = meanAlong(ip, xs, ys, n);
		TraceGeometry.completeDerived(m, pw, ph);
		res.storedRoi = work;
		return res;
	}

	/** Mean of bilinearly interpolated pixel values sampled every pixel along the path. */
	public static double meanAlong(ImageProcessor ip, float[] xs, float[] ys, int n) {
		if (ip == null) return Double.NaN;
		double[][] pts = TraceGeometry.resample(xs, ys, n, 1.0);
		double sum = 0;
		int count = 0;
		for (int i = 0; i < pts[0].length; i++) {
			double v = sample(ip, pts[0][i], pts[1][i]);
			if (!Double.isNaN(v)) {
				sum += v;
				count++;
			}
		}
		return count == 0 ? Double.NaN : sum / count;
	}

	private static double sample(ImageProcessor ip, double x, double y) {
		if (ip == null) return Double.NaN;
		if (x < 0 || y < 0 || x > ip.getWidth() - 1 || y > ip.getHeight() - 1) {
			int xi = (int) Math.round(x), yi = (int) Math.round(y);
			if (xi < 0 || yi < 0 || xi >= ip.getWidth() || yi >= ip.getHeight()) return Double.NaN;
			return ip.getPixelValue(xi, yi);
		}
		return ip.getInterpolatedValue(x, y);
	}

	/** Location of a point ROI / degenerate line. */
	private static double[] anchor(Roi roi) {
		if (roi == null) return new double[] {0, 0};
		FloatPolygon fp = roi.getFloatPolygon();
		if (fp != null && fp.npoints > 0) return new double[] {fp.xpoints[0], fp.ypoints[0]};
		Rectangle b = roi.getBounds();
		return new double[] {b.x, b.y};
	}

	/** Point measurement at an arbitrary location (single click with a line tool). */
	public static Result measurePoint(ImagePlus imp, double x, double y) {
		return measure(imp, new PointRoi(x, y), false);
	}
}
