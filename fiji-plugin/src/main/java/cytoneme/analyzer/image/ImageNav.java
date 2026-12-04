package cytoneme.analyzer.image;

import ij.ImagePlus;
import ij.gui.Roi;

/**
 * Helpers that hide the difference between hyperstacks (C/Z/T) and plain
 * stacks. "Frame" always means the time point the user is tracing on: the T
 * position when the image has T&gt;1, otherwise the Z/slice position (the
 * original macro treated slices as time points as well).
 */
public final class ImageNav {
	private ImageNav() {}

	/** True if time runs along the Z/slice axis (no T dimension but several slices). */
	private static boolean timeAlongZ(ImagePlus imp) {
		return imp.getNFrames() <= 1 && imp.getNSlices() > 1;
	}

	public static int frameCount(ImagePlus imp) {
		if (!imp.isHyperStack()) return imp.getStackSize();
		return imp.getNFrames() > 1 ? imp.getNFrames() : Math.max(1, imp.getNSlices());
	}

	/** Current 1-based frame. */
	public static int frameOf(ImagePlus imp) {
		if (!imp.isHyperStack()) return imp.getCurrentSlice();
		if (imp.getNFrames() > 1) return imp.getT();
		if (imp.getNSlices() > 1) return imp.getZ();
		return 1;
	}

	/** 1-based channel currently displayed. */
	public static int channelOf(ImagePlus imp) {
		return imp.isHyperStack() || imp.isComposite() ? imp.getC() : 1;
	}

	public static void gotoFrame(ImagePlus imp, int frame) {
		int n = frameCount(imp);
		if (frame < 1) frame = 1;
		if (frame > n) frame = n;
		if (!imp.isHyperStack()) {
			imp.setSlice(frame);
		} else if (imp.getNFrames() > 1) {
			imp.setPosition(imp.getC(), imp.getZ(), frame);
		} else {
			imp.setPosition(imp.getC(), frame, imp.getT());
		}
	}

	/** Moves one frame forward; returns false if already on the last frame. */
	public static boolean advance(ImagePlus imp) {
		int f = frameOf(imp);
		if (f >= frameCount(imp)) return false;
		gotoFrame(imp, f + 1);
		return true;
	}

	/** Restricts an overlay ROI to one frame (all channels/slices of that time point); frame 0 = everywhere. */
	public static void setRoiFrame(Roi roi, ImagePlus imp, int frame) {
		if (frame <= 0) {
			roi.setPosition(0);
			if (imp.isHyperStack()) roi.setPosition(0, 0, 0);
			return;
		}
		if (!imp.isHyperStack()) {
			roi.setPosition(frame);
		} else if (imp.getNFrames() > 1) {
			roi.setPosition(0, 0, frame);
		} else {
			roi.setPosition(0, frame, 0);
		}
	}

	/** Z&gt;1 together with T&gt;1: a real z-stack time-lapse that should be projected. */
	public static boolean hasRealZ(ImagePlus imp) {
		return imp.getNSlices() > 1 && imp.getNFrames() > 1;
	}

	/** Several slices and no T dimension: either a z-stack or a mislabelled time-lapse. */
	public static boolean slicesAmbiguous(ImagePlus imp) {
		return timeAlongZ(imp);
	}

	public static boolean isTimeLapse(ImagePlus imp) {
		return frameCount(imp) > 1;
	}
}
