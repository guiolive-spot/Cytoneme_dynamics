package cytoneme.analyzer;

import java.awt.GraphicsEnvironment;

import javax.swing.SwingUtilities;

import cytoneme.analyzer.gui.AnalyzerPanel;
import cytoneme.analyzer.gui.HelpDialog;
import ij.IJ;
import ij.ImagePlus;
import ij.WindowManager;
import ij.plugin.PlugIn;

/**
 * Entry point registered in plugins.config.
 * <ul>
 * <li>{@code ""} - open the control panel bound to the active image</li>
 * <li>{@code "load"} - open the panel and load a saved session</li>
 * <li>{@code "legacy"} - open the panel and import a legacy macro file</li>
 * <li>{@code "about"} - help / about window</li>
 * </ul>
 */
public class CytonemeAnalyzerPlugin implements PlugIn {

	@Override
	public void run(final String arg) {
		if (GraphicsEnvironment.isHeadless()) {
			IJ.log("Cytoneme Analyzer needs a graphical desktop.");
			return;
		}
		final ImagePlus imp = WindowManager.getCurrentImage();
		Runnable r = () -> {
			if ("about".equals(arg)) {
				HelpDialog.show(IJ.getInstance());
				return;
			}
			AnalyzerPanel panel = AnalyzerPanel.getInstance();
			panel.showPanel();
			if (imp != null && panel.getImage() != imp) {
				if ("load".equals(arg) || "legacy".equals(arg)) panel.setPromptForExistingSession(false);
				panel.bind(imp);
				panel.setPromptForExistingSession(true);
			}
			if (imp == null && panel.getImage() == null) {
				IJ.showStatus("Cytoneme Analyzer: open an image and click 'Use active image'.");
			}
			if ("load".equals(arg)) panel.loadSessionDialog();
			else if ("legacy".equals(arg)) panel.importLegacyDialog();
		};
		if (SwingUtilities.isEventDispatchThread()) r.run();
		else SwingUtilities.invokeLater(r);
	}
}
