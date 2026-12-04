package cytoneme.analyzer.model;

import ij.gui.Roi;

/**
 * One traced line (one row of the v2 CSV). Numeric fields that may be "empty"
 * in the CSV (Tortuosity, Angle, MeanIntensity) use {@link Double#NaN}.
 *
 * <p>Instances are treated as values: the session never mutates a trace in
 * place, it replaces it with a modified {@link #copy()}, which keeps undo
 * snapshots consistent.</p>
 */
public class Trace {

	public static final String MODE_DYNAMIC = "dynamic";
	public static final String MODE_STATIC = "static";

	public String group = "";
	public String sample = "";
	public String image = "";
	public String mode = MODE_DYNAMIC;
	public String id = "";
	public int frame = 1;
	public double time;
	public String timeUnit = "sec";
	public double xi, yi, xf, yf;
	public double length;
	public double euclidean;
	public double tortuosity = Double.NaN;
	public double angle = Double.NaN;
	public double meanIntensity = Double.NaN;
	public int channel = 1;
	public double pixelSize = 1;
	public String unit = "pixel";
	public String note = "";

	/** The ROI the trace was drawn with (pixel coordinates); may be null (e.g. imported rows). Not written to the CSV. */
	public transient Roi roi;
	/** True if {@link #roi} is a reconstruction (straight base-tip line) rather than the original trace. */
	public transient boolean roiApproximate;

	public boolean isAbsent() {
		return !(length > 0);
	}

	public boolean isDynamic() {
		return !MODE_STATIC.equalsIgnoreCase(mode);
	}

	public Trace copy() {
		Trace t = new Trace();
		t.group = group; t.sample = sample; t.image = image; t.mode = mode; t.id = id;
		t.frame = frame; t.time = time; t.timeUnit = timeUnit;
		t.xi = xi; t.yi = yi; t.xf = xf; t.yf = yf;
		t.length = length; t.euclidean = euclidean; t.tortuosity = tortuosity; t.angle = angle;
		t.meanIntensity = meanIntensity; t.channel = channel; t.pixelSize = pixelSize; t.unit = unit;
		t.note = note; t.roi = roi; t.roiApproximate = roiApproximate;
		return t;
	}

	/** Copies the geometric measurement values into this trace. */
	public void setMeasurement(Measurement m) {
		xi = m.xi; yi = m.yi; xf = m.xf; yf = m.yf;
		length = m.length; euclidean = m.euclidean;
		tortuosity = m.tortuosity; angle = m.angle;
		meanIntensity = m.meanIntensity;
	}

	/** Name used for the ROI in the overlay and in the RoiManager zip, e.g. {@code C001-f0007}. */
	public String roiName() {
		return roiName(id, frame);
	}

	public static String roiName(String id, int frame) {
		return id + "-f" + String.format(java.util.Locale.ROOT, "%04d", frame);
	}

	@Override
	public String toString() {
		return id + "@" + frame + " L=" + length;
	}
}
