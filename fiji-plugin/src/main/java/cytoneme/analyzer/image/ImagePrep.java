package cytoneme.analyzer.image;

import ij.ImagePlus;
import ij.gui.ImageWindow;
import ij.gui.StackWindow;
import ij.io.FileInfo;
import ij.plugin.ZProjector;

/** Image preparation helpers: maximum projection and slice/frame relabelling. */
public final class ImagePrep {
	private ImagePrep() {}

	/**
	 * Maximum-intensity projection over Z for every time point (and channel).
	 * The result is shown and returned; its calibration is copied from the source.
	 */
	public static ImagePlus maxProjectZ(ImagePlus imp, boolean show) {
		ImagePlus out = ZProjector.run(imp, "max all");
		if (out == null) return null;
		out.setCalibration(imp.getCalibration().copy());
		if (show) out.show();
		return out;
	}

	/**
	 * Relabels the Z dimension as T (in place). Valid when the image has no T
	 * dimension; the pixel order is identical so no data are moved.
	 */
	public static void slicesToFrames(ImagePlus imp) {
		int c = imp.getNChannels(), z = imp.getNSlices(), t = imp.getNFrames();
		if (t > 1 || z <= 1) return;
		imp.setDimensions(c, 1, z);
		imp.setOpenAsHyperStack(true);
		ImageWindow win = imp.getWindow();
		if (win != null) {
			new StackWindow(imp); // replaces the old window, keeps its location
		}
	}

	/** Directory the image was loaded from, or null if it is not on disk. */
	public static String directoryOf(ImagePlus imp) {
		FileInfo fi = imp.getOriginalFileInfo();
		if (fi == null || fi.directory == null || fi.directory.isEmpty()) return null;
		return fi.directory;
	}
}
