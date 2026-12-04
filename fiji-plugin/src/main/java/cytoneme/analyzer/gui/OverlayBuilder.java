package cytoneme.analyzer.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.util.List;

import cytoneme.analyzer.image.ImageNav;
import cytoneme.analyzer.model.CytonemeSession;
import cytoneme.analyzer.model.Trace;
import ij.ImagePlus;
import ij.gui.Line;
import ij.gui.OvalRoi;
import ij.gui.Overlay;
import ij.gui.PointRoi;
import ij.gui.Roi;
import ij.gui.TextRoi;

/**
 * Builds the display overlay from the session. Every ROI carries a frame
 * position so ImageJ itself shows only the traces of the displayed frame.
 */
public final class OverlayBuilder {

	public boolean showAllFrames = false;
	public boolean showGhost = true;
	public boolean showLabels = true;
	public Trace highlighted;

	private static final Font LABEL_FONT = new Font("SansSerif", Font.PLAIN, 10);

	public Overlay build(ImagePlus imp, CytonemeSession session, Overlay base) {
		Overlay ov = base == null ? new Overlay() : base.duplicate();
		String currentId = session.getCurrentId();
		int nFrames = ImageNav.frameCount(imp);
		List<Trace> traces = session.getTraces();
		for (Trace t : traces) {
			Color c = IdColors.forId(t.id);
			boolean hl = t == highlighted;
			int pos = showAllFrames ? 0 : t.frame;
			Roi shape = shapeOf(t);
			shape.setStrokeColor(showAllFrames && !t.id.equals(currentId) && !hl ? IdColors.withAlpha(c, 150) : c);
			shape.setStrokeWidth(hl ? 3 : (t.id.equals(currentId) ? 1.5 : 1));
			shape.setName(t.roiName());
			ImageNav.setRoiFrame(shape, imp, pos);
			ov.add(shape);
			if (showLabels) {
				TextRoi label = new TextRoi(t.xf + 3, t.yf - 12, t.id + (t.isAbsent() ? " (0)" : ""), LABEL_FONT);
				label.setStrokeColor(c);
				label.setAntiAlias(true);
				label.setName(t.roiName() + "-label");
				ImageNav.setRoiFrame(label, imp, pos);
				ov.add(label);
			}
			// ghost of the current cytoneme on the next frame
			if (showGhost && !showAllFrames && t.id.equals(currentId) && t.frame < nFrames && !t.isAbsent()) {
				Roi ghost = shapeOf(t);
				ghost.setStrokeColor(IdColors.withAlpha(c, 110));
				ghost.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f,
						new float[] {4f, 3f}, 0f));
				ghost.setName(t.roiName() + "-ghost");
				ImageNav.setRoiFrame(ghost, imp, t.frame + 1);
				ov.add(ghost);
			}
		}
		ov.drawLabels(false);
		ov.selectable(false);
		return ov;
	}

	/** Copy of the stored ROI, a reconstruction (straight base-tip line), or a small circle for absent rows. */
	static Roi shapeOf(Trace t) {
		if (t.isAbsent()) {
			return new OvalRoi(t.xi - 3, t.yi - 3, 6, 6);
		}
		if (t.roi != null && !(t.roi instanceof PointRoi)) {
			Roi r = (Roi) t.roi.clone();
			r.setStroke(null);
			return r;
		}
		return new Line(t.xi, t.yi, t.xf, t.yf);
	}
}
