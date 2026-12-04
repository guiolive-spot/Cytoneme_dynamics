package cytoneme.analyzer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import cytoneme.analyzer.image.ImageNav;
import cytoneme.analyzer.image.ImagePrep;
import ij.ImagePlus;
import ij.ImageStack;
import ij.gui.Line;
import ij.process.ShortProcessor;

public class ImageNavTest {

	private static ImagePlus stack(int c, int z, int t) {
		ImageStack st = new ImageStack(20, 10);
		for (int i = 0; i < c * z * t; i++) {
			ShortProcessor sp = new ShortProcessor(20, 10);
			sp.set(5, 5, i + 1); // unique marker per plane
			st.addSlice(sp);
		}
		ImagePlus imp = new ImagePlus("s", st);
		imp.setDimensions(c, z, t);
		if (c > 1 || (z > 1 && t > 1)) imp.setOpenAsHyperStack(true);
		return imp;
	}

	@Test
	public void plainStackUsesSliceAsFrame() {
		ImagePlus imp = stack(1, 1, 6);
		assertEquals(6, ImageNav.frameCount(imp));
		assertEquals(1, ImageNav.frameOf(imp));
		assertTrue(ImageNav.advance(imp));
		assertEquals(2, ImageNav.frameOf(imp));
		ImageNav.gotoFrame(imp, 6);
		assertFalse(ImageNav.advance(imp));
		Line l = new Line(1, 1, 5, 5);
		ImageNav.setRoiFrame(l, imp, 4);
		assertEquals(4, l.getPosition());
	}

	@Test
	public void hyperstackUsesT() {
		ImagePlus imp = stack(2, 3, 4);
		assertTrue(imp.isHyperStack());
		assertEquals(4, ImageNav.frameCount(imp));
		imp.setPosition(2, 2, 1);
		ImageNav.advance(imp);
		assertEquals(2, ImageNav.frameOf(imp));
		assertEquals(2, imp.getC()); // channel and slice kept
		assertEquals(2, imp.getZ());
		assertEquals(2, ImageNav.channelOf(imp));
		assertTrue(ImageNav.hasRealZ(imp));
		Line l = new Line(1, 1, 5, 5);
		ImageNav.setRoiFrame(l, imp, 3);
		assertEquals(3, l.getTPosition());
		assertEquals(0, l.getCPosition());
		assertEquals(0, l.getZPosition());
	}

	@Test
	public void maxProjectionKeepsTimeAndChannels() {
		ImagePlus imp = stack(2, 3, 4);
		imp.getCalibration().pixelWidth = 0.3;
		imp.getCalibration().frameInterval = 7;
		ImagePlus p = ImagePrep.maxProjectZ(imp, false);
		assertEquals(2, p.getNChannels());
		assertEquals(1, p.getNSlices());
		assertEquals(4, p.getNFrames());
		assertEquals(0.3, p.getCalibration().pixelWidth, 0);
		// plane (c=1, t=2) is the max over z=1..3 -> marker of z=3: index c + (z-1)*C + (t-1)*C*Z
		int expected = 1 + 2 * 2 + 1 * 6;
		assertEquals(expected, p.getStack().getProcessor(p.getStackIndex(1, 1, 2)).get(5, 5));
	}

	@Test
	public void slicesToFrames() {
		ImagePlus imp = stack(1, 5, 1);
		assertTrue(ImageNav.slicesAmbiguous(imp));
		ImagePrep.slicesToFrames(imp);
		assertEquals(1, imp.getNSlices());
		assertEquals(5, imp.getNFrames());
		assertFalse(ImageNav.slicesAmbiguous(imp));
		assertEquals(5, ImageNav.frameCount(imp));
	}
}
