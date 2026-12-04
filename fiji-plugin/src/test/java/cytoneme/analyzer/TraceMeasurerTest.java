package cytoneme.analyzer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import cytoneme.analyzer.measure.TraceMeasurer;
import cytoneme.analyzer.model.Measurement;
import ij.ImagePlus;
import ij.gui.Line;
import ij.gui.PointRoi;
import ij.gui.PolygonRoi;
import ij.gui.Roi;
import ij.measure.Calibration;
import ij.process.FloatPolygon;
import ij.process.FloatProcessor;

public class TraceMeasurerTest {
	private ImagePlus imp;

	@Before
	public void setUp() {
		FloatProcessor fp = new FloatProcessor(100, 100);
		for (int y = 0; y < 100; y++) for (int x = 0; x < 100; x++) fp.setf(x, y, x); // value = x
		imp = new ImagePlus("test", fp);
		Calibration cal = imp.getCalibration();
		cal.pixelWidth = cal.pixelHeight = 0.5;
		cal.setUnit("um");
	}

	@Test
	public void straightLine() {
		Line line = new Line(10, 10, 40, 50);
		imp.setRoi(line);
		Measurement m = TraceMeasurer.measure(imp, line, false).measurement;
		assertEquals(25.0, m.length, 1e-9);   // 50 px * 0.5
		assertEquals(25.0, m.euclidean, 1e-9);
		assertEquals(1.0, m.tortuosity, 1e-9);
		assertEquals(Math.toDegrees(Math.atan2(-40, 30)), m.angle, 1e-9);
		assertEquals(10, m.xi, 1e-9);
		assertEquals(50, m.yf, 1e-9);
		assertEquals(25.0, m.meanIntensity, 1e-6); // mean of x along the line = (10+40)/2
	}

	@Test
	public void segmentedLineLengthTortuosity() {
		PolygonRoi pl = new PolygonRoi(new float[] {10, 40, 40}, new float[] {10, 10, 50}, 3, Roi.POLYLINE);
		imp.setRoi(pl);
		Measurement m = TraceMeasurer.measure(imp, pl, false).measurement;
		assertEquals(35.0, m.length, 1e-6);
		assertEquals(25.0, m.euclidean, 1e-6);
		assertEquals(1.4, m.tortuosity, 1e-6);
		assertEquals(Math.toDegrees(Math.atan2(-40, 30)), m.angle, 1e-6);
	}

	@Test
	public void pointIsAbsent() {
		PointRoi p = new PointRoi(20, 30);
		Measurement m = TraceMeasurer.measure(imp, p, false).measurement;
		assertEquals(0.0, m.length, 0);
		assertEquals(0.0, m.euclidean, 0);
		assertTrue(Double.isNaN(m.tortuosity));
		assertTrue(Double.isNaN(m.angle));
		assertEquals(20, m.xi, 0);
		assertEquals(30, m.yf, 0);
		assertEquals(20.0, m.meanIntensity, 1e-9);
	}

	@Test
	public void lengthMatchesImageJGetLength() {
		// freehand line: Length must equal ImageJ's own (calibrated) value, as the macro logged it
		int n = 40;
		float[] xs = new float[n], ys = new float[n];
		for (int i = 0; i < n; i++) {
			xs[i] = 10 + i;
			ys[i] = 50 + (i % 2 == 0 ? 1 : -1); // jitter
		}
		PolygonRoi free = new PolygonRoi(new FloatPolygon(xs, ys), Roi.FREELINE);
		imp.setRoi(free);
		double expected = imp.getRoi().getLength();
		Measurement raw = TraceMeasurer.measure(imp, imp.getRoi(), false).measurement;
		assertEquals(expected, raw.length, 1e-9);
		Measurement smooth = TraceMeasurer.measure(imp, imp.getRoi(), true).measurement;
		assertTrue("spline fit should not lengthen a jittery trace: " + smooth.length + " vs " + raw.length,
				smooth.length <= raw.length + 1e-9);
		assertTrue(smooth.length >= 0.5 * 39 * 0.99); // never shorter than the chord
		assertEquals(0.5 * 39, smooth.length, 0.5);     // jitter essentially removed
		assertEquals(10, smooth.xi, 1e-6);              // base kept
		assertEquals(49, smooth.xf, 1e-6);              // tip kept
	}

	@Test
	public void smoothingPreservesRealCurvature() {
		// quarter circle, radius 40 px, sampled every ~1 px (like a freehand trace)
		int n = 64;
		float[] xs = new float[n], ys = new float[n];
		for (int i = 0; i < n; i++) {
			double a = Math.PI / 2 * i / (n - 1);
			xs[i] = (float) (10 + 40 * Math.cos(a));
			ys[i] = (float) (10 + 40 * Math.sin(a));
		}
		PolygonRoi free = new PolygonRoi(new FloatPolygon(xs, ys), Roi.FREELINE);
		imp.setRoi(free);
		double arc = Math.PI / 2 * 40 * 0.5;
		Measurement smooth = TraceMeasurer.measure(imp, imp.getRoi(), true).measurement;
		assertEquals(arc, smooth.length, arc * 0.03);
		assertTrue(smooth.tortuosity > 1.05);
	}
}
