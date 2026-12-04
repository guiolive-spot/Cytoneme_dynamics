package cytoneme.analyzer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import cytoneme.analyzer.model.Measurement;
import cytoneme.analyzer.model.TraceGeometry;

public class TraceGeometryTest {
	private static final double EPS = 1e-9;

	@Test
	public void euclideanUsesCalibration() {
		assertEquals(5.0, TraceGeometry.euclidean(0, 0, 3, 4, 1, 1), EPS);
		assertEquals(2.5, TraceGeometry.euclidean(0, 0, 3, 4, 0.5, 0.5), EPS);
		assertEquals(Math.sqrt(9 * 4 + 16), TraceGeometry.euclidean(0, 0, 3, 4, 2, 1), EPS);
	}

	@Test
	public void angleConventionMathematicalWithImageYDown() {
		assertEquals(0.0, TraceGeometry.angleDegrees(10, 10, 20, 10, 1, 1), EPS);   // right
		assertEquals(90.0, TraceGeometry.angleDegrees(10, 10, 10, 0, 1, 1), EPS);   // up on screen (y smaller)
		assertEquals(-90.0, TraceGeometry.angleDegrees(10, 10, 10, 20, 1, 1), EPS); // down on screen
		assertEquals(180.0, TraceGeometry.angleDegrees(10, 10, 0, 10, 1, 1), EPS);  // left: +180, never -180
		assertEquals(45.0, TraceGeometry.angleDegrees(0, 10, 10, 0, 1, 1), EPS);
		assertEquals(-135.0, TraceGeometry.angleDegrees(10, 0, 0, 10, 1, 1), EPS);
		assertTrue(Double.isNaN(TraceGeometry.angleDegrees(5, 5, 5, 5, 1, 1)));
	}

	@Test
	public void angleRespectsAnisotropicPixels() {
		// 1 px right, 1 px up, but pixels twice as tall -> atan2(2,1)
		assertEquals(Math.toDegrees(Math.atan2(2, 1)), TraceGeometry.angleDegrees(0, 1, 1, 0, 1, 2), EPS);
	}

	@Test
	public void tortuosity() {
		assertEquals(1.4, TraceGeometry.tortuosity(7, 5), EPS);
		assertTrue(Double.isNaN(TraceGeometry.tortuosity(0, 0)));
		assertTrue(Double.isNaN(TraceGeometry.tortuosity(3, 0))); // closed loop
	}

	@Test
	public void pathLengthAndTime() {
		float[] xs = {0, 3, 3};
		float[] ys = {0, 0, 4};
		assertEquals(7.0, TraceGeometry.pathLength(xs, ys, 3, 1, 1), EPS);
		assertEquals(3.5, TraceGeometry.pathLength(xs, ys, 3, 0.5, 0.5), EPS);
		assertEquals(0.0, TraceGeometry.time(1, 1.05), EPS);
		assertEquals(8.4, TraceGeometry.time(9, 1.05), 1e-12);
	}

	@Test
	public void resampleIncludesEndsAndSpacing() {
		float[] xs = {0, 10};
		float[] ys = {0, 0};
		double[][] r = TraceGeometry.resample(xs, ys, 2, 1.0);
		assertEquals(11, r[0].length);
		assertEquals(0.0, r[0][0], EPS);
		assertEquals(10.0, r[0][10], EPS);
		assertEquals(5.0, r[0][5], EPS);
		// corner
		double[][] r2 = TraceGeometry.resample(new float[] {0, 2, 2}, new float[] {0, 0, 2.5f}, 3, 1.0);
		assertEquals(2.0, r2[0][r2[0].length - 1], EPS);
		assertEquals(2.5, r2[1][r2[1].length - 1], EPS);
	}

	@Test
	public void completeDerivedAbsent() {
		Measurement m = new Measurement();
		m.xi = m.xf = 4;
		m.yi = m.yf = 4;
		m.length = 0;
		TraceGeometry.completeDerived(m, 0.2, 0.2);
		assertEquals(0.0, m.euclidean, EPS);
		assertTrue(Double.isNaN(m.tortuosity));
		assertTrue(Double.isNaN(m.angle));
	}
}
