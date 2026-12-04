package cytoneme.analyzer.io;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import cytoneme.analyzer.model.Trace;

/**
 * Reads and writes the v2 CSV format described in docs/DATA_FORMAT.md:
 * comma separated, UTF-8 (no BOM), header row, RFC 4180 quoting.
 */
public final class CsvIO {

	public static final String[] COLUMNS = {
		"Group", "Sample", "Image", "Mode", "CytonemeID", "Frame", "Time", "TimeUnit",
		"Xi", "Yi", "Xf", "Yf", "Length", "Euclidean", "Tortuosity", "Angle",
		"MeanIntensity", "Channel", "PixelSize", "Unit", "Note"
	};

	private CsvIO() {}

	// ----------------------------------------------------------------- write

	public static void write(File file, List<Trace> traces) throws IOException {
		File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
		Writer w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8);
		try {
			write(w, traces);
		} finally {
			w.close();
		}
		FileUtil.replace(tmp, file);
	}

	public static String toString(List<Trace> traces) {
		StringWriter sw = new StringWriter();
		try {
			write(sw, traces);
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
		return sw.toString();
	}

	public static void write(Writer w, List<Trace> traces) throws IOException {
		w.write(join(COLUMNS));
		w.write("\n");
		for (Trace t : traces) {
			String[] v = {
				t.group, t.sample, t.image, t.mode, t.id,
				Integer.toString(t.frame),
				Num.fmt(t.time, 6), t.timeUnit,
				Num.fmt(t.xi, 3), Num.fmt(t.yi, 3), Num.fmt(t.xf, 3), Num.fmt(t.yf, 3),
				Num.fmt(t.length, 4), Num.fmt(t.euclidean, 4),
				t.isAbsent() ? "" : Num.fmt(t.tortuosity, 4),
				t.isAbsent() ? "" : Num.fmt(t.angle, 2),
				Num.fmt(t.meanIntensity, 3),
				Integer.toString(t.channel),
				Num.fmt(t.pixelSize, 8), t.unit, t.note
			};
			w.write(join(v));
			w.write("\n");
		}
	}

	static String join(String[] values) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < values.length; i++) {
			if (i > 0) sb.append(',');
			sb.append(quote(values[i]));
		}
		return sb.toString();
	}

	/** RFC 4180: quote if the value contains a comma, quote, CR/LF or leading/trailing space. */
	public static String quote(String s) {
		if (s == null) return "";
		boolean needs = s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0
				|| s.indexOf('\r') >= 0 || (!s.isEmpty() && (s.charAt(0) == ' ' || s.charAt(s.length() - 1) == ' '));
		if (!needs) return s;
		return "\"" + s.replace("\"", "\"\"") + "\"";
	}

	// ------------------------------------------------------------------ read

	public static List<Trace> read(File file) throws IOException {
		Reader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8);
		try {
			return read(r);
		} finally {
			r.close();
		}
	}

	public static List<Trace> read(Reader reader) throws IOException {
		List<List<String>> rows = parse(reader);
		List<Trace> out = new ArrayList<Trace>();
		if (rows.isEmpty()) return out;
		Map<String, Integer> col = new HashMap<String, Integer>();
		List<String> header = rows.get(0);
		for (int i = 0; i < header.size(); i++) {
			String h = header.get(i).trim();
			if (i == 0 && h.startsWith("﻿")) h = h.substring(1);
			col.put(h.toLowerCase(Locale.ROOT), i);
		}
		if (!col.containsKey("cytonemeid") || !col.containsKey("length")) {
			throw new IOException("Not a Cytoneme Analyzer v2 CSV (missing CytonemeID/Length columns)");
		}
		for (int r = 1; r < rows.size(); r++) {
			List<String> row = rows.get(r);
			if (row.size() == 1 && row.get(0).trim().isEmpty()) continue;
			Trace t = new Trace();
			t.group = str(row, col, "group", "");
			t.sample = str(row, col, "sample", "");
			t.image = str(row, col, "image", "");
			t.mode = str(row, col, "mode", Trace.MODE_DYNAMIC).toLowerCase(Locale.ROOT);
			t.id = str(row, col, "cytonemeid", "");
			t.frame = Num.parseInt(str(row, col, "frame", ""), 1);
			t.time = zeroIfNaN(Num.parse(str(row, col, "time", "")));
			t.timeUnit = str(row, col, "timeunit", "sec");
			t.xi = zeroIfNaN(Num.parse(str(row, col, "xi", "")));
			t.yi = zeroIfNaN(Num.parse(str(row, col, "yi", "")));
			t.xf = zeroIfNaN(Num.parse(str(row, col, "xf", "")));
			t.yf = zeroIfNaN(Num.parse(str(row, col, "yf", "")));
			t.length = zeroIfNaN(Num.parse(str(row, col, "length", "")));
			t.euclidean = zeroIfNaN(Num.parse(str(row, col, "euclidean", "")));
			t.tortuosity = Num.parse(str(row, col, "tortuosity", ""));
			t.angle = Num.parse(str(row, col, "angle", ""));
			t.meanIntensity = Num.parse(str(row, col, "meanintensity", ""));
			t.channel = Num.parseInt(str(row, col, "channel", ""), 1);
			double ps = Num.parse(str(row, col, "pixelsize", ""));
			t.pixelSize = Double.isNaN(ps) ? 1 : ps;
			t.unit = str(row, col, "unit", "pixel");
			t.note = str(row, col, "note", "");
			out.add(t);
		}
		return out;
	}

	private static double zeroIfNaN(double v) {
		return Double.isNaN(v) ? 0 : v;
	}

	private static String str(List<String> row, Map<String, Integer> col, String name, String dflt) {
		Integer i = col.get(name);
		if (i == null || i >= row.size()) return dflt;
		return row.get(i);
	}

	/** RFC 4180 parser (handles quoted commas, doubled quotes and embedded newlines; CRLF or LF). */
	public static List<List<String>> parse(Reader in) throws IOException {
		BufferedReader r = new BufferedReader(in);
		List<List<String>> rows = new ArrayList<List<String>>();
		List<String> row = new ArrayList<String>();
		StringBuilder field = new StringBuilder();
		boolean inQuotes = false, fieldStarted = false, any = false;
		int c;
		while ((c = r.read()) != -1) {
			any = true;
			char ch = (char) c;
			if (inQuotes) {
				if (ch == '"') {
					r.mark(1);
					int n = r.read();
					if (n == '"') {
						field.append('"');
					} else {
						inQuotes = false;
						if (n != -1) r.reset();
					}
				} else {
					field.append(ch);
				}
			} else if (ch == '"' && field.length() == 0 && !fieldStarted) {
				inQuotes = true;
				fieldStarted = true;
			} else if (ch == ',') {
				row.add(field.toString());
				field.setLength(0);
				fieldStarted = false;
			} else if (ch == '\r') {
				// ignore; LF ends the record
			} else if (ch == '\n') {
				row.add(field.toString());
				rows.add(row);
				row = new ArrayList<String>();
				field.setLength(0);
				fieldStarted = false;
				any = false;
			} else {
				field.append(ch);
			}
		}
		if (any) {
			row.add(field.toString());
			rows.add(row);
		}
		return rows;
	}
}
