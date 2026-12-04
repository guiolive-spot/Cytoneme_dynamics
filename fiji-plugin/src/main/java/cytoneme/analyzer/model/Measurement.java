package cytoneme.analyzer.model;

/** Result of measuring one trace. Coordinates are in pixels, lengths in calibrated units. */
public class Measurement {
	public double xi, yi, xf, yf;
	public double length;
	public double euclidean;
	public double tortuosity = Double.NaN;
	public double angle = Double.NaN;
	public double meanIntensity = Double.NaN;

	public boolean isAbsent() {
		return !(length > 0);
	}

	@Override
	public String toString() {
		return String.format(java.util.Locale.ROOT, "(%.2f,%.2f)->(%.2f,%.2f) L=%.4f E=%.4f T=%.4f A=%.2f I=%.2f",
				xi, yi, xf, yf, length, euclidean, tortuosity, angle, meanIntensity);
	}
}
