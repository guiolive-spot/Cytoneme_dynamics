package cytoneme.analyzer.io;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

import cytoneme.analyzer.model.CytonemeSession;
import cytoneme.analyzer.model.SessionSettings;
import cytoneme.analyzer.model.Trace;
import cytoneme.analyzer.model.TraceGeometry;

/**
 * Reads/writes the tab-separated format of the original Cytoneme.ijm macro:
 * {@code ID Xi Yi Xf Yf Time Length} (dynamic tool) or
 * {@code ID Xi Yi Xf Yf Length} (static tool).
 */
public final class LegacyIO {

	private static final String SEP = "  \t"; // exactly what the macro printed

	private LegacyIO() {}

	/** Result of a legacy import. */
	public static class Result {
		public final List<Trace> traces = new ArrayList<Trace>();
		public boolean dynamic = true;
		/** Frame interval used to convert Time to Frame (given or inferred). */
		public double frameInterval = Double.NaN;
		public boolean intervalInferred;
	}

	// ---------------------------------------------------------------- write

	public static void write(File file, List<Trace> traces, boolean dynamic) throws IOException {
		Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8);
		try {
			write(w, traces, dynamic);
		} finally {
			w.close();
		}
	}

	public static void write(Writer w, List<Trace> traces, boolean dynamic) throws IOException {
		if (dynamic) w.write("ID" + SEP + "Xi" + SEP + "Yi" + SEP + "Xf" + SEP + "Yf" + SEP + "Time" + SEP + "Length\n");
		else w.write("ID" + SEP + "Xi" + SEP + "Yi" + SEP + "Xf" + SEP + "Yf" + SEP + "Length\n");
		for (Trace t : traces) {
			StringBuilder sb = new StringBuilder();
			sb.append(t.id).append(SEP)
				.append(Num.fmt(Math.round(t.xi), 0)).append(SEP)
				.append(Num.fmt(Math.round(t.yi), 0)).append(SEP)
				.append(Num.fmt(Math.round(t.xf), 0)).append(SEP)
				.append(Num.fmt(Math.round(t.yf), 0)).append(SEP);
			if (dynamic) sb.append(Num.fmt(t.time, 4)).append(SEP);
			sb.append(Num.fmt(t.length, 4)).append("\n");
			w.write(sb.toString());
		}
	}

	// ----------------------------------------------------------------- read

	/**
	 * Imports a legacy file.
	 *
	 * @param frameInterval time per frame used to derive Frame from Time; if
	 *        not positive, it is inferred as the smallest positive difference
	 *        between distinct Time values.
	 * @param template supplies Group, Sample, Image, TimeUnit, PixelSize and
	 *        Unit for the imported rows (the legacy file does not store them).
	 */
	public static Result read(File file, double frameInterval, SessionSettings template) throws IOException {
		Reader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8);
		try {
			return read(r, frameInterval, template);
		} finally {
			r.close();
		}
	}

	public static Result read(Reader reader, double frameInterval, SessionSettings template) throws IOException {
		BufferedReader br = new BufferedReader(reader);
		List<String[]> rows = new ArrayList<String[]>();
		String line;
		boolean dynamic = true;
		boolean headerSeen = false;
		while ((line = br.readLine()) != null) {
			String trimmed = line.trim();
			if (trimmed.isEmpty()) continue;
			String[] parts = trimmed.split("\\s*\\t\\s*|\\s{2,}");
			for (int i = 0; i < parts.length; i++) parts[i] = parts[i].trim();
			if (!headerSeen && parts[0].equalsIgnoreCase("ID")) {
				headerSeen = true;
				dynamic = false;
				for (String p : parts) if (p.equalsIgnoreCase("Time")) dynamic = true;
				continue;
			}
			if (!headerSeen) {
				// headerless file: infer from column count
				dynamic = parts.length >= 7;
				headerSeen = true;
			}
			rows.add(parts);
		}
		int needed = dynamic ? 7 : 6;
		Result res = new Result();
		res.dynamic = dynamic;

		double interval = frameInterval;
		if (dynamic && !(interval > 0)) {
			TreeSet<Double> times = new TreeSet<Double>();
			for (String[] p : rows) if (p.length >= needed) {
				double t = Num.parse(p[5]);
				if (!Double.isNaN(t)) times.add(Math.round(t * 1e6) / 1e6);
			}
			double min = Double.POSITIVE_INFINITY;
			Double prev = null;
			for (Double t : times) {
				if (prev != null && t - prev > 1e-9) min = Math.min(min, t - prev);
				prev = t;
			}
			interval = Double.isInfinite(min) ? 1.0 : Math.round(min * 1e6) / 1e6;
			res.intervalInferred = true;
		}
		res.frameInterval = dynamic ? interval : Double.NaN;

		SessionSettings s = template == null ? new SessionSettings() : template;
		double pw = s.pixelSize > 0 ? s.pixelSize : 1;
		int staticCounter = 1;
		for (String[] p : rows) {
			if (p.length < needed) continue;
			Trace t = new Trace();
			t.group = s.group;
			t.sample = s.sample;
			t.image = s.imageTitle;
			t.timeUnit = s.timeUnit;
			t.pixelSize = pw;
			t.unit = s.unit;
			t.mode = dynamic ? Trace.MODE_DYNAMIC : Trace.MODE_STATIC;
			String legacyId = p[0];
			t.xi = Num.parse(p[1]);
			t.yi = Num.parse(p[2]);
			t.xf = Num.parse(p[3]);
			t.yf = Num.parse(p[4]);
			if (dynamic) {
				t.id = legacyId;
				t.time = Num.parse(p[5]);
				t.frame = (int) Math.round(t.time / interval) + 1;
				t.length = Num.parse(p[6]);
			} else {
				// the static macro used the image title as "ID" for every row
				t.id = CytonemeSession.formatId(staticCounter++);
				t.note = "legacy ID: " + legacyId;
				t.frame = 1;
				t.time = 0;
				t.length = Num.parse(p[5]);
			}
			if (Double.isNaN(t.length) || Double.isNaN(t.xi) || Double.isNaN(t.yi)) continue;
			if (Double.isNaN(t.xf)) t.xf = t.xi;
			if (Double.isNaN(t.yf)) t.yf = t.yi;
			if (t.length > 0) {
				t.euclidean = TraceGeometry.euclidean(t.xi, t.yi, t.xf, t.yf, pw, pw);
				t.tortuosity = TraceGeometry.tortuosity(t.length, t.euclidean);
				t.angle = TraceGeometry.angleDegrees(t.xi, t.yi, t.xf, t.yf, pw, pw);
			} else {
				t.length = 0;
				t.euclidean = 0;
			}
			res.traces.add(t);
		}
		return res;
	}

	/** True if the file looks like a v2 CSV (has a CytonemeID header column). */
	public static boolean looksLikeV2(File f) throws IOException {
		BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8));
		try {
			String first = br.readLine();
			return first != null && first.toLowerCase(Locale.ROOT).contains("cytonemeid");
		} finally {
			br.close();
		}
	}
}
