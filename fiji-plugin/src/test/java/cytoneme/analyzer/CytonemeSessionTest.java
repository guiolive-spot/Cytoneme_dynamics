package cytoneme.analyzer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import cytoneme.analyzer.model.CytonemeSession;
import cytoneme.analyzer.model.Measurement;
import cytoneme.analyzer.model.SessionSettings;
import cytoneme.analyzer.model.Trace;

public class CytonemeSessionTest {

	static Measurement line(double len) {
		Measurement m = new Measurement();
		m.xi = 1; m.yi = 2; m.xf = 4; m.yf = 6;
		m.length = len;
		m.euclidean = len == 0 ? 0 : 5;
		m.tortuosity = len == 0 ? Double.NaN : len / 5;
		return m;
	}

	private static CytonemeSession session() {
		CytonemeSession s = new CytonemeSession();
		SessionSettings st = new SessionSettings();
		st.group = "WT";
		st.sample = "3";
		st.frameInterval = 2.0;
		st.timeUnit = "min";
		st.pixelSize = 0.2;
		st.unit = "um";
		s.setSettingsSilently(st);
		return s;
	}

	@Test
	public void sequentialIds() {
		CytonemeSession s = session();
		assertEquals("C001", s.getCurrentId());
		s.add(s.createTrace(s.getCurrentId(), 1, 1, line(5)));
		assertEquals("C002", s.newCytoneme());
		// pressing "new" again without recording must not skip numbers
		assertEquals("C002", s.newCytoneme());
		s.add(s.createTrace(s.getCurrentId(), 1, 1, line(5)));
		assertEquals("C003", s.newCytoneme());
		assertEquals(4, s.getNextIdNumber());
		assertEquals("C001", CytonemeSession.formatId(1));
		assertEquals("C1000", CytonemeSession.formatId(1000));
		assertEquals(12, CytonemeSession.parseIdNumber("C012"));
		assertEquals(-1, CytonemeSession.parseIdNumber("12928"));
	}

	@Test
	public void createTraceComputesTime() {
		CytonemeSession s = session();
		Trace t = s.createTrace("C001", 4, 2, line(3));
		assertEquals(6.0, t.time, 1e-12);
		assertEquals("min", t.timeUnit);
		assertEquals("dynamic", t.mode);
		assertEquals(2, t.channel);
		assertEquals("WT", t.group);
		SessionSettings st = s.getSettings().copy();
		st.dynamic = false;
		s.setSettingsSilently(st);
		Trace u = s.createTrace("C002", 4, 1, line(3));
		assertEquals(0.0, u.time, 0);
		assertEquals("static", u.mode);
	}

	@Test
	public void duplicateFrameIsReplaced() {
		CytonemeSession s = session();
		String id = s.getCurrentId();
		s.add(s.createTrace(id, 1, 1, line(2)));
		s.add(s.createTrace(id, 2, 1, line(3)));
		assertEquals(1, s.findRow(id, 2));
		assertEquals(-1, s.findRow(id, 3));
		int idx = s.addOrReplace(s.createTrace(id, 2, 1, line(9)), true);
		assertEquals(1, idx);
		assertEquals(2, s.size());
		assertEquals(9.0, s.get(1).length, 0);
		// explicit "keep both" is still possible through addOrReplace(false)
		s.addOrReplace(s.createTrace(id, 2, 1, line(1)), false);
		assertEquals(3, s.size());
	}

	@Test
	public void deleteAndUndo() {
		CytonemeSession s = session();
		for (int f = 1; f <= 4; f++) s.add(s.createTrace("C001", f, 1, line(f)));
		s.delete(0, 2);
		assertEquals(2, s.size());
		assertEquals(2, s.get(0).frame);
		assertEquals(4, s.get(1).frame);
		assertTrue(s.undo());
		assertEquals(4, s.size());
		assertEquals(3, s.get(2).frame);
		assertTrue(s.undo()); // undo the 4th add
		assertEquals(3, s.size());
		while (s.undo()) { /* drain */ }
		assertEquals(0, s.size());
		assertFalse(s.undo());
	}

	@Test
	public void idCounterNeverReusesAfterDeleteOrUndo() {
		CytonemeSession s = session();
		s.add(s.createTrace(s.getCurrentId(), 1, 1, line(1)));   // C001
		s.newCytoneme();
		s.add(s.createTrace(s.getCurrentId(), 1, 1, line(1)));   // C002
		s.delete(1);
		String next = s.newCytoneme();
		assertFalse(s.hasId(next)); // never an ID that already has rows
		assertNotEquals("C001", next);
		s.undo(); // restores C002 row
		assertTrue(s.hasId("C002"));
		String n2 = s.newCytoneme();
		assertFalse(s.hasId(n2));
		assertTrue(CytonemeSession.parseIdNumber(n2) >= 3);
	}

	@Test
	public void continueExistingId() {
		CytonemeSession s = session();
		s.add(s.createTrace("C001", 1, 1, line(1)));
		s.newCytoneme();
		s.add(s.createTrace("C002", 1, 1, line(1)));
		s.continueCytoneme("C001");
		assertEquals("C001", s.getCurrentId());
		s.add(s.createTrace(s.getCurrentId(), 2, 1, line(1)));
		assertEquals(2, s.tracesOf("C001").size());
		assertEquals("C003", s.newCytoneme());
	}

	@Test
	public void loadRestoresCounter() {
		CytonemeSession s = session();
		List<Trace> l = new ArrayList<Trace>();
		Trace a = s.createTrace("C007", 1, 1, line(1));
		Trace b = s.createTrace("12928", 1, 1, line(1)); // legacy numeric id
		l.add(a);
		l.add(b);
		s.load(l);
		assertEquals("C008", s.getCurrentId());
		assertFalse(s.canUndo());
	}

	@Test
	public void staticModeAllocatesFreshIds() {
		CytonemeSession s = session();
		assertEquals("C001", s.allocateId());
		assertEquals("C002", s.allocateId());
	}

	@Test
	public void settingsUpdateRecomputesRows() {
		CytonemeSession s = session();
		s.add(s.createTrace("C001", 3, 1, line(4)));
		SessionSettings st = s.getSettings().copy();
		st.frameInterval = 0.5;
		st.pixelSize = 0.4; // doubled
		st.group = "Mutant, B";
		s.updateSettings(st);
		Trace t = s.get(0);
		assertEquals(1.0, t.time, 1e-12);
		assertEquals(8.0, t.length, 1e-12);
		assertEquals(10.0, t.euclidean, 1e-12);
		assertEquals("Mutant, B", t.group);
		assertTrue(s.undo());
		assertEquals(4.0, s.get(0).length, 0);
		assertEquals(2.0, s.getSettings().frameInterval, 0);
	}

	@Test
	public void noteEditIsUndoable() {
		CytonemeSession s = session();
		s.add(s.createTrace("C001", 1, 1, line(4)));
		Trace before = s.get(0);
		s.setNote(0, "branching");
		assertEquals("branching", s.get(0).note);
		assertEquals("", before.note); // snapshot not mutated
		s.undo();
		assertEquals("", s.get(0).note);
	}

	@Test
	public void baseNameSanitised() {
		SessionSettings st = new SessionSettings();
		st.group = "Wild type";
		st.sample = "1";
		assertEquals("Wild type_Sample_1", st.baseName());
		st.group = "a/b:c";
		assertEquals("a_b_c_Sample_1", st.baseName());
		assertEquals("min", SessionSettings.normalizeTimeUnit("minutes"));
		assertEquals("h", SessionSettings.normalizeTimeUnit("hr"));
		assertEquals("sec", SessionSettings.normalizeTimeUnit("s"));
		assertEquals("um", SessionSettings.normalizeUnit("micron"));
		assertEquals("um", SessionSettings.normalizeUnit("µm"));
	}
}
