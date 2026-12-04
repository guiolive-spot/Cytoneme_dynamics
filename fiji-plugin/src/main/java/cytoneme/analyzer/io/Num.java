package cytoneme.analyzer.io;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Locale-independent number formatting/parsing for the CSV files. */
public final class Num {
	private Num() {}

	/** Formats with at most {@code decimals} decimals, trailing zeros removed; NaN/infinite -> "". */
	public static String fmt(double v, int decimals) {
		if (Double.isNaN(v) || Double.isInfinite(v)) return "";
		BigDecimal bd = new BigDecimal(v).setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros();
		if (bd.signum() == 0) return "0";
		return bd.toPlainString();
	}

	/** Parses a number; empty, "NA", "NaN" or garbage -> NaN. Accepts a decimal comma if there is no dot. */
	public static double parse(String s) {
		if (s == null) return Double.NaN;
		String t = s.trim();
		if (t.isEmpty() || t.equalsIgnoreCase("NA") || t.equalsIgnoreCase("NaN")) return Double.NaN;
		if (t.indexOf('.') < 0 && t.indexOf(',') >= 0) t = t.replace(',', '.');
		try {
			return Double.parseDouble(t);
		} catch (NumberFormatException e) {
			return Double.NaN;
		}
	}

	public static int parseInt(String s, int dflt) {
		double d = parse(s);
		return Double.isNaN(d) ? dflt : (int) Math.round(d);
	}
}
