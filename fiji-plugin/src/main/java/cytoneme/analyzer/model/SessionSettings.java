package cytoneme.analyzer.model;

/** Experiment/session metadata entered in the control panel. */
public class SessionSettings {

	public static final String[] TIME_UNITS = {"sec", "min", "h"};

	public String group = "";
	public String sample = "1";
	public String imageTitle = "";
	public boolean dynamic = true;
	public double frameInterval = 1.0;
	public String timeUnit = "sec";
	public double pixelSize = 1.0;
	public String unit = "pixel";

	public SessionSettings copy() {
		SessionSettings s = new SessionSettings();
		s.group = group; s.sample = sample; s.imageTitle = imageTitle; s.dynamic = dynamic;
		s.frameInterval = frameInterval; s.timeUnit = timeUnit; s.pixelSize = pixelSize; s.unit = unit;
		return s;
	}

	public String mode() {
		return dynamic ? Trace.MODE_DYNAMIC : Trace.MODE_STATIC;
	}

	/** File base name {@code <Group>_Sample_<N>} with characters illegal in file names replaced. */
	public String baseName() {
		String g = group == null || group.trim().isEmpty() ? "Group" : group.trim();
		String s = sample == null || sample.trim().isEmpty() ? "0" : sample.trim();
		return sanitize(g) + "_Sample_" + sanitize(s);
	}

	public static String sanitize(String s) {
		return s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
	}

	/**
	 * Maps the many spellings ImageJ and users use for time units onto
	 * {@code sec}, {@code min} or {@code h}. Unknown values default to {@code sec}.
	 */
	public static String normalizeTimeUnit(String u) {
		if (u == null) return "sec";
		String s = u.trim().toLowerCase(java.util.Locale.ROOT);
		if (s.startsWith("min")) return "min";
		if (s.equals("h") || s.startsWith("hr") || s.startsWith("hour")) return "h";
		return "sec";
	}

	/** Normalises spatial unit spellings for the CSV: micron / \u00b5m / \u03bcm -&gt; {@code um}. */
	public static String normalizeUnit(String u) {
		if (u == null || u.trim().isEmpty()) return "pixel";
		String s = u.trim();
		String l = s.toLowerCase(java.util.Locale.ROOT);
		if (l.equals("micron") || l.equals("microns") || l.equals("\u00b5m") || l.equals("\u03bcm") || l.equals("um")) return "um";
		if (l.equals("pixels")) return "pixel";
		return s;
	}
}
