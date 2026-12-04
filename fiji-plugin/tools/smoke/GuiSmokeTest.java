import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

import cytoneme.analyzer.gui.AnalyzerPanel;
import cytoneme.analyzer.image.ImageNav;
import cytoneme.analyzer.io.CsvIO;
import cytoneme.analyzer.io.LegacyIO;
import cytoneme.analyzer.io.RoiZipIO;
import cytoneme.analyzer.model.CytonemeSession;
import cytoneme.analyzer.model.SessionSettings;
import cytoneme.analyzer.model.Trace;
import ij.IJ;
import ij.ImageJ;
import ij.ImagePlus;
import ij.Menus;
import ij.gui.ImageCanvas;
import ij.gui.ImageWindow;
import ij.gui.Line;
import ij.gui.PolygonRoi;
import ij.gui.Roi;

/**
 * Headful GUI smoke test (run under Xvfb, see run-smoke.sh). Usage:
 *   GuiSmokeTest <image.tif> <work dir> <screenshot.png>
 * The image is copied into the work dir so autosave never writes next to the original.
 */
public class GuiSmokeTest {
	static int failures = 0;
	static Robot robot;

	static void check(boolean ok, String what) {
		System.out.println((ok ? "PASS  " : "FAIL  ") + what);
		if (!ok) failures++;
	}

	static <T> T edt(Callable<T> c) throws Exception {
		AtomicReference<T> r = new AtomicReference<T>();
		AtomicReference<Exception> err = new AtomicReference<Exception>();
		SwingUtilities.invokeAndWait(() -> {
			try { r.set(c.call()); } catch (Exception e) { err.set(e); }
		});
		if (err.get() != null) throw err.get();
		return r.get();
	}

	static void idle(int ms) throws Exception {
		Thread.sleep(ms);
		SwingUtilities.invokeAndWait(() -> {});
		SwingUtilities.invokeAndWait(() -> {});
	}

	static Point screen(ImageCanvas c, double x, double y) {
		Point p = c.getLocationOnScreen();
		return new Point(p.x + c.screenXD(x), p.y + c.screenYD(y));
	}

	static void drag(ImageCanvas c, double[][] pts) throws Exception {
		Point p0 = screen(c, pts[0][0], pts[0][1]);
		robot.mouseMove(p0.x, p0.y);
		idle(80);
		robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
		for (int i = 1; i < pts.length; i++) {
			Point p = screen(c, pts[i][0], pts[i][1]);
			robot.mouseMove(p.x, p.y);
			Thread.sleep(15);
		}
		robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
		idle(400);
	}

	static void click(ImageCanvas c, double x, double y, int count) throws Exception {
		Point p = screen(c, x, y);
		robot.mouseMove(p.x, p.y);
		idle(60);
		for (int i = 0; i < count; i++) {
			robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
			robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
			Thread.sleep(count > 1 ? 60 : 10);
		}
		idle(400);
	}

	static void key(int code) throws Exception {
		robot.keyPress(code);
		robot.keyRelease(code);
		idle(300);
	}

	public static void main(String[] args) throws Exception {
		File src = new File(args[0]);
		File work = new File(args[1]);
		File shot = new File(args[2]);
		work.mkdirs();
		for (File f : work.listFiles()) f.delete();
		File img = new File(work, src.getName());
		Files.copy(src.toPath(), img.toPath(), StandardCopyOption.REPLACE_EXISTING);
		// install the jar like a user would (plugins/ folder) to check the menu entries
		File plugins = new File(work, "plugins");
		plugins.mkdirs();
		Files.copy(new File(args[3]).toPath(), new File(plugins, new File(args[3]).getName()).toPath(),
				StandardCopyOption.REPLACE_EXISTING);
		System.setProperty("plugins.dir", work.getPath());
		robot = new Robot();
		robot.setAutoDelay(5);

		ImageJ ij = new ImageJ();
		ij.exitWhenQuitting(true);
		ij.setLocation(0, 0);
		java.util.Hashtable<?, ?> cmds = Menus.getCommands();
		for (String cmd : new String[] {"Cytoneme Analyzer", "Load session...", "Import legacy macro file...", "About / Help"}) {
			Object cls = cmds.get(cmd);
			check(cls != null && cls.toString().startsWith("cytoneme.analyzer.CytonemeAnalyzerPlugin"),
					"menu command '" + cmd + "' installed from plugins/ -> " + cls);
		}
		IJ.run("About / Help");
		idle(800);
		boolean helpShown = false;
		for (java.awt.Window w : java.awt.Window.getWindows()) {
			if (w instanceof javax.swing.JDialog && w.isShowing() && ((javax.swing.JDialog) w).getTitle().contains("Help")) {
				helpShown = true;
				w.dispose();
			}
		}
		check(helpShown, "About / Help dialog opens from the menu");
		final ImagePlus imp = IJ.openImage(img.getPath());
		ImageWindow.setNextLocation(0, 110);
		imp.show();
		idle(1500);
		check(imp.getWindow() != null, "sample image shown: " + imp);

		IJ.runPlugIn("cytoneme.analyzer.CytonemeAnalyzerPlugin", "");
		idle(1500);
		final AnalyzerPanel panel = AnalyzerPanel.getOpenInstance();
		check(panel != null && panel.isVisible(), "control panel open");
		check(panel.getImage() == imp, "panel bound to sample image");
		SessionSettings s0 = panel.getSession().getSettings();
		check("Wild type".equals(s0.group) && "1".equals(s0.sample), "group/sample parsed from title: " + s0.group + " / " + s0.sample);
		check(Math.abs(s0.pixelSize - imp.getCalibration().pixelWidth) < 1e-12 && "um".equals(s0.unit),
				"pixel size pre-filled from calibration: " + s0.pixelSize + " " + s0.unit);
		check(s0.dynamic, "dynamic mode chosen for a 43-frame movie");

		// edit frame interval like a user would -> written back to the calibration
		edt(() -> {
			SessionSettings s = panel.getSession().getSettings().copy();
			s.frameInterval = 1.05;
			s.timeUnit = "min";
			panel.applySettings(s);
			panel.setDuplicatePolicy(AnalyzerPanel.DuplicatePolicy.REPLACE);
			return null;
		});
		check(Math.abs(imp.getCalibration().frameInterval - 1.05) < 1e-12 && "min".equals(imp.getCalibration().getTimeUnit()),
				"frame interval written back to image calibration");

		// ---- programmatic records through the same path the listeners use
		edt(() -> { ImageNav.gotoFrame(imp, 1); return null; });
		edt(() -> {
			float[] xs = {225, 226, 226, 227, 228, 228, 229}, ys = {235, 246, 257, 268, 279, 290, 300};
			imp.setRoi(new PolygonRoi(xs, ys, xs.length, Roi.FREELINE));
			return panel.recordRoi(imp.getRoi());
		});
		check(panel.getSession().size() == 1, "freehand ROI recorded (rows=" + panel.getSession().size() + ")");
		check(ImageNav.frameOf(imp) == 2, "auto-advanced to frame 2 (now " + ImageNav.frameOf(imp) + ")");
		check(imp.getRoi() == null, "selection cleared after record");
		edt(() -> { imp.setRoi(new Line(225, 235, 230, 310)); return panel.recordRoi(imp.getRoi()); });
		edt(() -> panel.recordPoint(225, 235));
		check(panel.getSession().size() == 3 && ImageNav.frameOf(imp) == 4, "line + absent point on frames 2,3; now frame " + ImageNav.frameOf(imp));
		Trace absent = panel.getSession().get(2);
		check(absent.length == 0 && absent.frame == 3 && Double.isNaN(absent.tortuosity), "single point gives Length 0 on frame 3");
		// duplicate on frame 3 -> replaced, not duplicated
		edt(() -> { ImageNav.gotoFrame(imp, 3); imp.setRoi(new Line(225, 235, 232, 318)); return panel.recordRoi(imp.getRoi()); });
		check(panel.getSession().size() == 3 && panel.getSession().get(2).length > 0, "re-measuring C001 on frame 3 replaced the row");
		Trace t2 = panel.getSession().get(1);
		check(Math.abs(t2.time - 1.05) < 1e-9 && "min".equals(t2.timeUnit), "Time = (Frame-1)*interval: " + t2.time);
		check(imp.getOverlay() != null && imp.getOverlay().size() > 0, "overlay populated (" + imp.getOverlay().size() + " items)");

		File csv = new File(work, "Wild type_Sample_1.csv");
		File zip = new File(work, "Wild type_Sample_1_rois.zip");
		check(csv.exists() && zip.exists(), "autosaved " + csv.getName() + " and " + zip.getName());

		// ---- real mouse / keyboard via java.awt.Robot
		final ImageCanvas canvas = imp.getCanvas();
		edt(() -> { imp.getWindow().toFront(); canvas.requestFocus(); return null; });
		idle(300);
		key(KeyEvent.VK_C);
		check("C002".equals(panel.getSession().getCurrentId()), "'c' key on canvas -> new ID " + panel.getSession().getCurrentId());

		edt(() -> { ImageNav.gotoFrame(imp, 5); return null; });
		IJ.setTool("freeline");
		idle(200);
		int before = panel.getSession().size();
		double[][] path = new double[30][];
		for (int i = 0; i < 30; i++) path[i] = new double[] {415 + i * 0.6 + Math.sin(i / 3.0) * 1.5, 225 + i * 2.1};
		drag(canvas, path);
		check(panel.getSession().size() == before + 1, "Robot freehand drag auto-recorded via RoiListener COMPLETED");
		if (panel.getSession().size() == before + 1) {
			Trace t = panel.getSession().get(before);
			check("C002".equals(t.id) && t.frame == 5 && t.length > 5, "  -> " + t.id + " frame " + t.frame + " L=" + t.length
					+ " roi=" + (t.roi == null ? null : t.roi.getTypeAsString()));
		}
		check(ImageNav.frameOf(imp) == 6, "advanced to frame 6 after mouse release");

		before = panel.getSession().size();
		click(canvas, 415, 225, 1);
		check(panel.getSession().size() == before + 1 && panel.getSession().get(before).length == 0,
				"Robot single click with freehand tool -> Length 0 (absent) on frame 6");

		IJ.setTool("line");
		idle(200);
		before = panel.getSession().size();
		drag(canvas, new double[][] {{415, 225}, {419, 240}, {424, 255}, {428, 270}});
		check(panel.getSession().size() == before + 1 && panel.getSession().get(before).roi instanceof Line,
				"Robot straight-line drag recorded via canvas MouseListener fallback");

		IJ.setTool("polyline");
		idle(200);
		before = panel.getSession().size();
		click(canvas, 415, 225, 1);
		click(canvas, 422, 250, 1);
		click(canvas, 431, 283, 2);
		idle(500);
		boolean segOk = panel.getSession().size() == before + 1;
		check(segOk, "Robot segmented line (double-click to finish) recorded via COMPLETED"
				+ (segOk ? " L=" + panel.getSession().get(before).length : " rows=" + panel.getSession().size()
				+ " roi=" + imp.getRoi()));

		// Enter records an existing selection when auto-record is off
		edt(() -> { panel.getAutoAdvanceBox().setSelected(true); return null; });
		before = panel.getSession().size();
		edt(() -> { panel.newCytoneme(); imp.setRoi(new Line(530, 120, 548, 95)); imp.getWindow().toFront(); canvas.requestFocus(); return null; });
		idle(300);
		key(KeyEvent.VK_ENTER);
		check(panel.getSession().size() == before + 1 && "C003".equals(panel.getSession().get(before).id),
				"Enter key on canvas records the current selection as C003");
		check(imp.getWindow() != null && ij.isShowing(), "ImageJ not disturbed by intercepted keys");

		// ---- delete + undo
		int n = panel.getSession().size();
		edt(() -> { panel.getTable().setRowSelectionInterval(0, 0); panel.deleteSelected(); return null; });
		check(panel.getSession().size() == n - 1, "delete selected row");
		edt(() -> { panel.undo(); return null; });
		check(panel.getSession().size() == n, "undo restores it");

		// ---- static mode
		edt(() -> {
			SessionSettings s = panel.getSession().getSettings().copy();
			s.dynamic = false;
			panel.applySettings(s);
			imp.setRoi(new Line(100, 100, 120, 110));
			panel.recordRoi(imp.getRoi());
			imp.setRoi(new Line(150, 100, 170, 130));
			panel.recordRoi(imp.getRoi());
			return null;
		});
		List<Trace> all = panel.getSession().getTraces();
		Trace sa = all.get(all.size() - 2), sb = all.get(all.size() - 1);
		check(!sa.id.equals(sb.id) && sa.time == 0 && "static".equals(sb.mode), "static mode: fresh IDs " + sa.id + "," + sb.id + ", Time 0");
		edt(() -> {
			panel.undo();
			panel.undo(); // remove the two static rows
			SessionSettings s = panel.getSession().getSettings().copy();
			s.dynamic = true;
			panel.applySettings(s);
			return null;
		});
		check(panel.getSession().getSettings().dynamic && "C003".equals(panel.getSession().get(panel.getSession().size() - 1).id),
				"two undos remove the static rows; back to dynamic mode");

		// ---- autosave content
		List<Trace> saved = CsvIO.read(csv);
		check(saved.size() == panel.getSession().size(), "CSV rows (" + saved.size() + ") == table rows (" + panel.getSession().size() + ")");
		String text = new String(Files.readAllBytes(csv.toPath()), StandardCharsets.UTF_8);
		System.out.println("----- " + csv.getName() + " -----");
		System.out.print(text);
		System.out.println("-----");
		Map<String, Roi> rois = RoiZipIO.read(zip);
		check(rois.size() == saved.size(), "ROI zip entries: " + rois.keySet());

		// ---- legacy export & reload session
		File legacy = new File(work, "Wild type_Sample_1_legacy.txt");
		LegacyIO.write(legacy, panel.getSession().getTraces(), true);
		System.out.println("----- legacy export -----");
		System.out.print(new String(Files.readAllBytes(legacy.toPath()), StandardCharsets.UTF_8));
		final int rows = panel.getSession().size();
		edt(() -> panel.loadSession(csv));
		check(panel.getSession().size() == rows, "Load session restores " + rows + " rows");
		check("C004".equals(panel.getSession().getCurrentId()), "next ID after load = " + panel.getSession().getCurrentId());
		int withRoi = 0;
		for (Trace t : panel.getSession().getTraces()) if (t.roi != null && !t.roiApproximate) withRoi++;
		check(withRoi == rows, "ROIs re-attached from zip: " + withRoi);

		// ---- screenshot: all traces with labels, one row selected (highlighted)
		edt(() -> {
			panel.getSession().continueCytoneme("C002");
			int idx = panel.getSession().findRow("C002", 5);
			int view = panel.getTable().convertRowIndexToView(idx);
			panel.getTable().setRowSelectionInterval(view, view);
			panel.getShowAllBox().setSelected(true);
			panel.rebuildOverlay();
			IJ.setTool("freeline");
			imp.getWindow().toFront();
			panel.toFront();
			return null;
		});
		idle(1200);
		Rectangle a = imp.getWindow().getBounds(), b = panel.getBounds(), c = ij.getBounds();
		Rectangle u = a.union(b).union(c);
		BufferedImage bi = robot.createScreenCapture(u);
		shot.getParentFile().mkdirs();
		ImageIO.write(bi, "png", shot);
		check(shot.exists(), "screenshot written: " + shot + " (" + u.width + "x" + u.height + ")");

		// ---- hyperstack C=2,Z=3,T=4: max projection helper, channel recording
		final File hsDir = new File(work, "hyperstack");
		hsDir.mkdirs();
		final ImagePlus hs = IJ.createImage("HS_Sample_2", "16-bit ramp", 200, 100, 2, 3, 4);
		hs.show();
		idle(800);
		edt(() -> { panel.setPromptForExistingSession(false); panel.bind(hs); panel.maxProject(); panel.setSaveDirectory(hsDir); return null; });
		idle(800);
		ImagePlus proj = panel.getImage();
		check(proj != hs && proj.getNSlices() == 1 && proj.getNFrames() == 4 && proj.getNChannels() == 2,
				"Max-project Z bound the projection: " + proj);
		edt(() -> {
			proj.setPosition(2, 1, 1);
			proj.setRoi(new Line(10, 10, 60, 40));
			return panel.recordRoi(proj.getRoi());
		});
		Trace ht = panel.getSession().get(0);
		check(panel.getSession().size() == 1 && ht.channel == 2 && ht.frame == 1 && ImageNav.frameOf(proj) == 2,
				"hyperstack trace: channel " + ht.channel + ", frame " + ht.frame + ", advanced to T=" + ImageNav.frameOf(proj));
		check(new File(hsDir, "HS_Sample_2.csv").exists(), "hyperstack session autosaved as HS_Sample_2.csv");
		final ImagePlus zs = IJ.createImage("Z_as_time", "8-bit ramp", 100, 50, 6);
		zs.show();
		idle(600);
		edt(() -> { panel.bind(zs); panel.setSaveDirectory(hsDir); panel.treatSlicesAsFrames(); return null; });
		idle(600);
		check(zs.getNFrames() == 6 && zs.getNSlices() == 1 && panel.getImage() == zs, "Treat slices as frames: T=" + zs.getNFrames());

		System.out.println(failures == 0 ? "ALL CHECKS PASSED" : failures + " CHECK(S) FAILED");
		System.exit(failures == 0 ? 0 : 1);
	}
}
