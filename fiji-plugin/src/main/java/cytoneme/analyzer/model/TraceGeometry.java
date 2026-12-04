package cytoneme.analyzer.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure geometry used for the measurements. No ImageJ dependencies so it is
 * trivially unit-testable.
 *
 * <p>Conventions (see docs/DATA_FORMAT.md): coordinates are image pixels with
 * y growing <em>downward</em>; angles are reported in a mathematical frame
 * (0 deg = +x / right, counter-clockwise positive with y pointing up), in the
 * range (-180, 180].</p>
 */
public final class TraceGeometry {

	private TraceGeometry() {}

	/** Calibrated straight-line distance between base and tip. */
	public static double euclidean(double xi, double yi, double xf, double yf, double pw, double ph) {
		double dx = (xf - xi) * pw;
		double dy = (yf - yi) * ph;
		return Math.sqrt(dx * dx + dy * dy);
	}

	/**
	 * Direction base to tip in degrees, 0 = +x, counter-clockwise with y up,
	 * range (-180, 180]. Returns NaN if base and tip coincide.
	 */
	public static double angleDegrees(double xi, double yi, double xf, double yf, double pw, double ph) {
		double dx = (xf - xi) * pw;
		double dy = -(yf - yi) * ph; // image y grows downward
		if (dx == 0 && dy == 0) return Double.NaN;
		double a = Math.toDegrees(Math.atan2(dy, dx));
		if (a <= -180.0) a += 360.0;
		if (a > 180.0) a -= 360.0;
		return a;
	}

	/** Length / Euclidean; NaN when length is 0 (absent) or base and tip coincide. */
	public static double tortuosity(double length, double euclidean) {
		if (!(length > 0) || !(euclidean > 0)) return Double.NaN;
		return length / euclidean;
	}

	/** Calibrated length of an open polyline. */
	public static double pathLength(float[] xs, float[] ys, int n, double pw, double ph) {
		double len = 0;
		for (int i = 1; i < n; i++) {
			double dx = (xs[i] - xs[i - 1]) * pw;
			double dy = (ys[i] - ys[i - 1]) * ph;
			len += Math.sqrt(dx * dx + dy * dy);
		}
		return len;
	}

	/** Time of a 1-based frame: (frame - 1) * interval. */
	public static double time(int frame, double frameInterval) {
		return (frame - 1) * frameInterval;
	}

	/**
	 * Resamples an open polyline at (approximately) equal spacing {@code step}
	 * pixels, always including the first and last vertex. Returns {xs, ys}.
	 */
	public static double[][] resample(float[] xs, float[] ys, int n, double step) {
		List<double[]> pts = new ArrayList<double[]>();
		if (n <= 0) return new double[][] {new double[0], new double[0]};
		pts.add(new double[] {xs[0], ys[0]});
		double carry = 0; // distance travelled since the last emitted point
		for (int i = 1; i < n; i++) {
			double x0 = xs[i - 1], y0 = ys[i - 1];
			double dx = xs[i] - x0, dy = ys[i] - y0;
			double seg = Math.sqrt(dx * dx + dy * dy);
			if (seg == 0) continue;
			double d = step - carry;
			while (d <= seg) {
				pts.add(new double[] {x0 + dx * d / seg, y0 + dy * d / seg});
				d += step;
			}
			carry = seg - (d - step);
		}
		double[] last = pts.get(pts.size() - 1);
		if (n > 1 && (last[0] != xs[n - 1] || last[1] != ys[n - 1])) {
			pts.add(new double[] {xs[n - 1], ys[n - 1]});
		}
		double[] rx = new double[pts.size()], ry = new double[pts.size()];
		for (int i = 0; i < rx.length; i++) {
			rx[i] = pts.get(i)[0];
			ry[i] = pts.get(i)[1];
		}
		return new double[][] {rx, ry};
	}

	/**
	 * Removes hand jitter from a traced path: resample at 1 px, apply a moving
	 * average of {@code window} samples (end points kept fixed) and return
	 * anchor points every {@code anchorSpacing} px (first and last point
	 * included). A spline through these anchors gives the smoothed trace.
	 */
	public static float[][] smoothAnchors(float[] xs, float[] ys, int n, int window, double anchorSpacing) {
		double[][] r = resample(xs, ys, n, 1.0);
		int m = r[0].length;
		double[] sx = new double[m], sy = new double[m];
		int h = Math.max(0, window / 2);
		for (int i = 0; i < m; i++) {
			int k = Math.min(h, Math.min(i, m - 1 - i)); // shrink the window near the ends
			double ax = 0, ay = 0;
			for (int j = i - k; j <= i + k; j++) {
				ax += r[0][j];
				ay += r[1][j];
			}
			sx[i] = ax / (2 * k + 1);
			sy[i] = ay / (2 * k + 1);
		}
		int step = Math.max(1, (int) Math.round(anchorSpacing));
		List<float[]> pts = new ArrayList<float[]>();
		for (int i = 0; i < m; i += step) pts.add(new float[] {(float) sx[i], (float) sy[i]});
		if ((m - 1) % step != 0) {
			if (pts.size() > 1 && (m - 1) % step < step / 2) pts.remove(pts.size() - 1); // avoid a tiny last segment
			pts.add(new float[] {(float) sx[m - 1], (float) sy[m - 1]});
		}
		float[] ax = new float[pts.size()], ay = new float[pts.size()];
		for (int i = 0; i < ax.length; i++) {
			ax[i] = pts.get(i)[0];
			ay[i] = pts.get(i)[1];
		}
		return new float[][] {ax, ay};
	}

	/**
	 * Fills the derived fields (euclidean, tortuosity, angle) of a measurement
	 * from its base/tip and length.
	 */
	public static void completeDerived(Measurement m, double pw, double ph) {
		if (m.isAbsent()) {
			m.length = 0;
			m.euclidean = 0;
			m.tortuosity = Double.NaN;
			m.angle = Double.NaN;
			return;
		}
		m.euclidean = euclidean(m.xi, m.yi, m.xf, m.yf, pw, ph);
		m.tortuosity = tortuosity(m.length, m.euclidean);
		m.angle = angleDegrees(m.xi, m.yi, m.xf, m.yf, pw, ph);
	}
}
