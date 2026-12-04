package cytoneme.analyzer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

import org.junit.Assume;
import org.junit.Test;

import cytoneme.analyzer.io.LegacyIO;
import cytoneme.analyzer.model.SessionSettings;
import cytoneme.analyzer.model.Trace;

public class LegacyIOTest {

	private static SessionSettings template() {
		SessionSettings s = new SessionSettings();
		s.group = "Wild type";
		s.sample = "1";
		s.imageTitle = "Wild type_Sample_1.tif";
		s.timeUnit = "min";
		s.pixelSize = 0.1988738173471267;
		s.unit = "um";
		return s;
	}

	@Test
	public void importsRepositorySampleFile() throws Exception {
		File f = new File("../Experiment_data_sample/WT/Wild type_Sample_1.csv");
		Assume.assumeTrue("sample data not present", f.exists());
		LegacyIO.Result r = LegacyIO.read(f, Double.NaN, template());
		assertTrue(r.dynamic);
		assertTrue(r.intervalInferred);
		assertEquals(1.05, r.frameInterval, 1e-9);
		assertEquals(298, r.traces.size());
		Trace first = r.traces.get(0);
		assertEquals("12928", first.id);
		assertEquals(9, first.frame);            // 8.4 / 1.05 + 1
		assertEquals(8.4, first.time, 1e-9);
		assertEquals(0.0, first.length, 0);
		assertTrue(Double.isNaN(first.tortuosity));
		Trace second = r.traces.get(1);
		assertEquals(10, second.frame);
		assertEquals(4.3899, second.length, 1e-9);
		assertEquals(215, second.xi, 0);
		assertEquals(264, second.yf, 0);
		double eu = Math.hypot(18, 7) * 0.1988738173471267;
		assertEquals(eu, second.euclidean, 1e-9);
		assertEquals(4.3899 / eu, second.tortuosity, 1e-9);
		// base (215,257) -> tip (197,264): left and down -> between -180 and -90
		assertTrue(second.angle < -90 && second.angle > -180);
		assertEquals("Wild type", second.group);
	}

	@Test
	public void importsAllSampleFiles() throws Exception {
		File dir = new File("../Experiment_data_sample");
		Assume.assumeTrue(dir.isDirectory());
		for (File sub : dir.listFiles()) {
			if (!sub.isDirectory()) continue;
			for (File f : sub.listFiles()) {
				LegacyIO.Result r = LegacyIO.read(f, Double.NaN, template());
				assertTrue(f.getName(), r.traces.size() > 100);
				for (Trace t : r.traces) assertTrue(t.frame >= 1);
			}
		}
	}

	@Test
	public void givenIntervalIsUsed() throws Exception {
		String txt = "ID  \tXi  \tYi  \tXf  \tYf  \tTime  \tLength\n"
				+ "5  \t10  \t10  \t10  \t10  \t0  \t0\n"
				+ "5  \t10  \t10  \t13  \t14  \t20  \t1.5\n";
		LegacyIO.Result r = LegacyIO.read(new StringReader(txt), 10, template());
		assertEquals(2, r.traces.size());
		assertEquals(1, r.traces.get(0).frame);
		assertEquals(3, r.traces.get(1).frame);
	}

	@Test
	public void staticFileGetsFreshIds() throws Exception {
		String txt = "ID  \tXi  \tYi  \tXf  \tYf  \tLength\n"
				+ "My image.tif  \t1  \t2  \t3  \t4  \t5.5\n"
				+ "My image.tif  \t5  \t5  \t9  \t5  \t2\n";
		LegacyIO.Result r = LegacyIO.read(new StringReader(txt), Double.NaN, template());
		assertTrue(!r.dynamic);
		assertEquals(2, r.traces.size());
		assertEquals("C001", r.traces.get(0).id);
		assertEquals("C002", r.traces.get(1).id);
		assertEquals("static", r.traces.get(1).mode);
		assertEquals("legacy ID: My image.tif", r.traces.get(0).note);
		assertEquals(5.5, r.traces.get(0).length, 0);
	}

	@Test
	public void writeMatchesMacroLayoutAndRoundTrips() throws Exception {
		List<Trace> l = new ArrayList<Trace>();
		Trace a = CsvIOTest.sample("WT", "C001", 1, 0);
		a.xi = a.xf = 215; a.yi = a.yf = 256;
		Trace b = CsvIOTest.sample("WT", "C001", 2, 4.38991);
		b.xi = 215; b.yi = 257; b.xf = 197; b.yf = 264;
		l.add(a);
		l.add(b);
		StringWriter w = new StringWriter();
		LegacyIO.write(w, l, true);
		String[] lines = w.toString().split("\n");
		assertEquals("ID  \tXi  \tYi  \tXf  \tYf  \tTime  \tLength", lines[0]);
		assertEquals("C001  \t215  \t256  \t215  \t256  \t0  \t0", lines[1]);
		assertEquals("C001  \t215  \t257  \t197  \t264  \t1.05  \t4.3899", lines[2]);
		LegacyIO.Result r = LegacyIO.read(new StringReader(w.toString()), 1.05, template());
		assertEquals(2, r.traces.size());
		assertEquals(2, r.traces.get(1).frame);
		assertEquals(4.3899, r.traces.get(1).length, 1e-9);

		StringWriter ws = new StringWriter();
		LegacyIO.write(ws, l, false);
		assertEquals("ID  \tXi  \tYi  \tXf  \tYf  \tLength", ws.toString().split("\n")[0]);
	}
}
