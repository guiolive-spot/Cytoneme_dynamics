package cytoneme.analyzer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import cytoneme.analyzer.io.RoiZipIO;
import cytoneme.analyzer.model.Trace;
import ij.gui.Line;
import ij.gui.PointRoi;
import ij.gui.PolygonRoi;
import ij.gui.Roi;

public class RoiZipIOTest {
	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	@Test
	public void roundTrip() throws Exception {
		List<Trace> l = new ArrayList<Trace>();
		Trace a = CsvIOTest.sample("WT", "C001", 1, 0);
		a.roi = new PointRoi(10, 12);
		Trace b = CsvIOTest.sample("WT", "C001", 2, 5);
		b.roi = new PolygonRoi(new float[] {1, 5, 9}, new float[] {2, 8, 3}, 3, Roi.FREELINE);
		Trace c = CsvIOTest.sample("WT", "C002", 2, 5);
		c.roi = new Line(3, 4, 30, 40);
		Trace d = CsvIOTest.sample("WT", "12928", 3, 2); // imported, approximate -> not written
		d.roi = new Line(0, 0, 1, 1);
		d.roiApproximate = true;
		l.add(a); l.add(b); l.add(c); l.add(d);
		File f = new File(tmp.getRoot(), "WT_Sample_1_rois.zip");
		RoiZipIO.write(f, l);
		Map<String, Roi> rois = RoiZipIO.read(f);
		assertEquals(3, rois.size());
		assertTrue(rois.containsKey("C001-f0001"));
		assertTrue(rois.get("C001-f0002") instanceof PolygonRoi);
		assertEquals(Roi.FREELINE, rois.get("C001-f0002").getType());
		assertEquals(3, rois.get("C001-f0002").getFloatPolygon().npoints);
		Line line = (Line) rois.get("C002-f0002");
		assertEquals(30.0, line.x2d, 1e-6);

		List<Trace> fresh = new ArrayList<Trace>();
		for (Trace t : l) {
			Trace x = t.copy();
			x.roi = null;
			fresh.add(x);
		}
		assertEquals(3, RoiZipIO.attach(fresh, rois));
		assertNotNull(fresh.get(1).roi);
		assertNull(fresh.get(3).roi);
	}
}
