package cytoneme.analyzer.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The in-memory measurement table plus the cytoneme-ID bookkeeping.
 *
 * <ul>
 * <li>IDs are sequential and collision-free: {@code C001, C002, ...}. The
 * counter never goes backwards within a session, even after deletes.</li>
 * <li>At most one row per (ID, frame) is expected; {@link #findRow} lets the
 * caller detect a duplicate and {@link #replace} it.</li>
 * <li>Every mutating call pushes an undo snapshot.</li>
 * </ul>
 */
public class CytonemeSession {

	public interface Listener {
		void sessionChanged(CytonemeSession session);
	}

	private static final Pattern ID_PATTERN = Pattern.compile("^C(\\d+)$");
	private static final int MAX_UNDO = 100;

	private SessionSettings settings = new SessionSettings();
	private List<Trace> traces = new ArrayList<Trace>();
	private int nextIdNumber = 1;
	private String currentId;
	private final Deque<Snapshot> undoStack = new ArrayDeque<Snapshot>();
	private final List<Listener> listeners = new ArrayList<Listener>();

	private static class Snapshot {
		final List<Trace> traces;
		final int nextIdNumber;
		final String currentId;
		final SessionSettings settings;
		final String label;

		Snapshot(CytonemeSession s, String label) {
			this.traces = new ArrayList<Trace>(s.traces);
			this.nextIdNumber = s.nextIdNumber;
			this.currentId = s.currentId;
			this.settings = s.settings.copy();
			this.label = label;
		}
	}

	// ---------------------------------------------------------------- IDs

	public static String formatId(int n) {
		return String.format(Locale.ROOT, "C%03d", n);
	}

	/** Returns the number of a {@code Cnnn} ID, or -1 for any other ID (e.g. legacy numeric IDs). */
	public static int parseIdNumber(String id) {
		if (id == null) return -1;
		Matcher m = ID_PATTERN.matcher(id.trim());
		if (!m.matches()) return -1;
		try {
			return Integer.parseInt(m.group(1));
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** The ID that the next recorded trace (dynamic mode) is assigned to. Created lazily. */
	public String getCurrentId() {
		if (currentId == null) currentId = allocateId();
		return currentId;
	}

	/**
	 * Starts a new cytoneme and returns its ID. If the current ID has not been
	 * used yet it is kept, so pressing "new" repeatedly never leaves gaps.
	 */
	public String newCytoneme() {
		if (currentId != null && !hasId(currentId) && parseIdNumber(currentId) > 0) {
			return currentId;
		}
		currentId = allocateId();
		fire();
		return currentId;
	}

	/** Makes {@code id} the current cytoneme (continue tracing an existing structure). */
	public void continueCytoneme(String id) {
		if (id == null || id.trim().isEmpty()) return;
		currentId = id.trim();
		fire();
	}

	/** Allocates a fresh ID (used for every trace in static mode). */
	public String allocateId() {
		int n = Math.max(nextIdNumber, maxIdNumber() + 1);
		nextIdNumber = n + 1;
		return formatId(n);
	}

	public int getNextIdNumber() {
		return Math.max(nextIdNumber, maxIdNumber() + 1);
	}

	private int maxIdNumber() {
		int max = 0;
		for (Trace t : traces) max = Math.max(max, parseIdNumber(t.id));
		if (currentId != null) max = Math.max(max, parseIdNumber(currentId) - 1);
		return max;
	}

	public boolean hasId(String id) {
		for (Trace t : traces) if (t.id.equals(id)) return true;
		return false;
	}

	// --------------------------------------------------------------- rows

	public List<Trace> getTraces() {
		return Collections.unmodifiableList(traces);
	}

	public int size() {
		return traces.size();
	}

	public Trace get(int index) {
		return traces.get(index);
	}

	public int indexOf(Trace t) {
		for (int i = 0; i < traces.size(); i++) if (traces.get(i) == t) return i;
		return -1;
	}

	/** Index of the row for (id, frame), or -1. */
	public int findRow(String id, int frame) {
		for (int i = 0; i < traces.size(); i++) {
			Trace t = traces.get(i);
			if (t.frame == frame && t.id.equals(id)) return i;
		}
		return -1;
	}

	/** All rows of one cytoneme sorted by frame. */
	public List<Trace> tracesOf(String id) {
		List<Trace> out = new ArrayList<Trace>();
		for (Trace t : traces) if (t.id.equals(id)) out.add(t);
		Collections.sort(out, (a, b) -> Integer.compare(a.frame, b.frame));
		return out;
	}

	/** Distinct IDs in order of first appearance. */
	public List<String> ids() {
		List<String> out = new ArrayList<String>();
		for (Trace t : traces) if (!out.contains(t.id)) out.add(t.id);
		return out;
	}

	public int add(Trace t) {
		pushUndo("add " + t.id);
		traces.add(t);
		fire();
		return traces.size() - 1;
	}

	public void replace(int index, Trace t) {
		pushUndo("replace " + t.id);
		traces.set(index, t);
		fire();
	}

	/**
	 * Adds the trace, replacing an existing row with the same (ID, frame) if
	 * {@code replaceDuplicate} is true. Returns the row index.
	 */
	public int addOrReplace(Trace t, boolean replaceDuplicate) {
		int existing = findRow(t.id, t.frame);
		if (existing >= 0 && replaceDuplicate) {
			replace(existing, t);
			return existing;
		}
		return add(t);
	}

	public void delete(int... indices) {
		if (indices == null || indices.length == 0) return;
		pushUndo("delete " + indices.length + " row(s)");
		int[] sorted = indices.clone();
		java.util.Arrays.sort(sorted);
		for (int i = sorted.length - 1; i >= 0; i--) {
			int idx = sorted[i];
			if (idx >= 0 && idx < traces.size() && (i == sorted.length - 1 || sorted[i + 1] != idx)) {
				traces.remove(idx);
			}
		}
		fire();
	}

	public void setNote(int index, String note) {
		Trace t = traces.get(index).copy();
		String n = note == null ? "" : note;
		if (n.equals(t.note)) return;
		pushUndo("note");
		t.note = n;
		traces.set(index, t);
		fire();
	}

	/** Replaces everything (used when loading a session). Clears undo history. */
	public void load(List<Trace> loaded) {
		traces = new ArrayList<Trace>(loaded);
		undoStack.clear();
		currentId = null;
		nextIdNumber = maxIdNumber() + 1;
		fire();
	}

	public void clear() {
		pushUndo("clear");
		traces.clear();
		fire();
	}

	// ------------------------------------------------------------ settings

	public SessionSettings getSettings() {
		return settings;
	}

	/**
	 * Applies new settings and updates existing rows: group/sample/time unit,
	 * Time = (Frame-1) * interval for dynamic rows, and lengths rescaled if the
	 * pixel size changed (lengths are stored calibrated).
	 */
	public void updateSettings(SessionSettings s) {
		SessionSettings old = settings;
		boolean rowsAffected = !traces.isEmpty() && (
				!eq(old.group, s.group) || !eq(old.sample, s.sample) || !eq(old.timeUnit, s.timeUnit)
				|| old.frameInterval != s.frameInterval || old.pixelSize != s.pixelSize
				|| !eq(old.unit, s.unit) || !eq(old.imageTitle, s.imageTitle));
		if (rowsAffected) pushUndo("settings");
		settings = s.copy();
		if (rowsAffected) {
			for (int i = 0; i < traces.size(); i++) {
				Trace t = traces.get(i).copy();
				t.group = s.group;
				t.sample = s.sample;
				if (s.imageTitle != null && !s.imageTitle.isEmpty()) t.image = s.imageTitle;
				t.timeUnit = s.timeUnit;
				t.time = t.isDynamic() ? TraceGeometry.time(t.frame, s.frameInterval) : 0;
				if (t.pixelSize > 0 && s.pixelSize > 0 && t.pixelSize != s.pixelSize) {
					double f = s.pixelSize / t.pixelSize;
					t.length *= f;
					t.euclidean *= f;
				}
				t.pixelSize = s.pixelSize;
				t.unit = s.unit;
				traces.set(i, t);
			}
		}
		fire();
	}

	/** Sets settings without touching rows or undo (initialisation). */
	public void setSettingsSilently(SessionSettings s) {
		settings = s.copy();
	}

	private static boolean eq(String a, String b) {
		return a == null ? b == null : a.equals(b);
	}

	// ---------------------------------------------------------------- undo

	private void pushUndo(String label) {
		undoStack.push(new Snapshot(this, label));
		while (undoStack.size() > MAX_UNDO) undoStack.removeLast();
	}

	public boolean canUndo() {
		return !undoStack.isEmpty();
	}

	public String undoLabel() {
		return undoStack.isEmpty() ? null : undoStack.peek().label;
	}

	/** Reverts the last change. Returns false if there was nothing to undo. */
	public boolean undo() {
		if (undoStack.isEmpty()) return false;
		Snapshot s = undoStack.pop();
		traces = new ArrayList<Trace>(s.traces);
		// keep the ID counter monotonic so an undone ID is never handed out twice
		nextIdNumber = Math.max(nextIdNumber, s.nextIdNumber);
		currentId = s.currentId;
		settings = s.settings;
		fire();
		return true;
	}

	// ----------------------------------------------------------- listeners

	public void addListener(Listener l) {
		listeners.add(l);
	}

	public void removeListener(Listener l) {
		listeners.remove(l);
	}

	private void fire() {
		for (Listener l : new ArrayList<Listener>(listeners)) l.sessionChanged(this);
	}

	// ------------------------------------------------------------- helpers

	/** Builds a trace for the current settings. */
	public Trace createTrace(String id, int frame, int channel, Measurement m) {
		Trace t = new Trace();
		SessionSettings s = settings;
		t.group = s.group;
		t.sample = s.sample;
		t.image = s.imageTitle;
		t.mode = s.mode();
		t.id = id;
		t.frame = frame;
		t.time = s.dynamic ? TraceGeometry.time(frame, s.frameInterval) : 0;
		t.timeUnit = s.timeUnit;
		t.channel = channel;
		t.pixelSize = s.pixelSize;
		t.unit = s.unit;
		t.setMeasurement(m);
		return t;
	}
}
