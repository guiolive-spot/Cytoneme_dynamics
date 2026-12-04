package cytoneme.analyzer.gui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Frame;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.event.HyperlinkEvent;

import cytoneme.analyzer.Version;

/** Non-modal About / Help window. */
public final class HelpDialog {
	private HelpDialog() {}

	public static final String CITATION =
		"Barbosa, G.O. &amp; Kornberg, T.B. (2022). Protocol for ex vivo time lapse imaging of <i>Drosophila melanogaster</i> cytonemes. <i>STAR Protocols</i> 3, 101138. "
		+ "<a href='https://doi.org/10.1016/j.xpro.2022.101138'>https://doi.org/10.1016/j.xpro.2022.101138</a>";

	public static String html() {
		return "<html><body style='font-family:sans-serif;font-size:11pt;margin:8px'>"
			+ "<h2>Cytoneme Analyzer " + Version.VERSION + "</h2>"
			+ "<p>Manual tracing of cytonemes / filopodia in time-lapse movies and static images. "
			+ "Version 2 of the Cytoneme Analysis tool: successor of the <tt>Cytoneme.ijm</tt> macro toolset "
			+ "(https://github.com/gbarbosabio/Cytoneme_dynamics). Project page: https://github.com/guiolive-spot/Cytoneme_dynamics</p>"
			+ "<h3>Quick start</h3><ol>"
			+ "<li>Open the image (a time-lapse; if it has Z slices use <b>Max-project Z</b> in the panel; "
			+ "if slices are really time points use <b>Treat slices as frames</b>).</li>"
			+ "<li>Open <i>Plugins &gt; Cytoneme Analyzer &gt; Cytoneme Analyzer</i>. Check Group, Sample, "
			+ "frame interval and pixel size (pre-filled from the image calibration).</li>"
			+ "<li>Pick a line tool in the ImageJ toolbar (freehand line recommended; segmented and straight "
			+ "lines work too) and choose <b>Dynamic</b> (time-lapse) or <b>Static</b>.</li>"
			+ "<li>Trace from the <b>base</b> to the <b>tip</b> of the cytoneme. On mouse release the trace is "
			+ "recorded and the movie advances one frame. Keep tracing the same cytoneme frame after frame.</li>"
			+ "<li>Before it appears / after it retracts, just <b>click once</b> at its base: Length 0 is recorded.</li>"
			+ "<li>Press <b>c</b> (or <i>New cytoneme</i>) to start the next cytoneme. To go back to an earlier one, "
			+ "select one of its rows and click <i>Continue selected</i>.</li>"
			+ "<li>Everything is saved automatically next to the image as <tt>&lt;Group&gt;_Sample_&lt;N&gt;.csv</tt> "
			+ "and <tt>&lt;Group&gt;_Sample_&lt;N&gt;_rois.zip</tt>. Use <i>Load session</i> to resume later.</li>"
			+ "</ol>"
			+ "<h3>Keyboard (image window focused)</h3><ul>"
			+ "<li><b>c</b> &ndash; new cytoneme ID</li>"
			+ "<li><b>Enter</b> &ndash; record the current selection (useful with auto-record off or after "
			+ "adjusting a line)</li>"
			+ "<li><b>&lt;</b> / <b>&gt;</b> &ndash; previous / next frame (standard ImageJ)</li></ul>"
			+ "<h3>Notes</h3><ul>"
			+ "<li>Measuring the same cytoneme twice on a frame asks to replace the earlier trace.</li>"
			+ "<li>Selecting a row in the table jumps to its frame and highlights the trace. "
			+ "<i>Delete</i> removes rows, <i>Undo</i> reverts the last change.</li>"
			+ "<li>Length is the calibrated path length as reported by ImageJ (identical to the old macro). "
			+ "Hand jitter makes freehand traces slightly longer than the structure; <i>Smooth freehand "
			+ "traces</i> fits a spline before measuring (off by default for comparability with old data).</li>"
			+ "<li>Angle: base &rarr; tip, degrees, 0 = right, counter-clockwise (y up).</li>"
			+ "<li><i>Export legacy</i> writes the old tab-separated <tt>ID Xi Yi Xf Yf Time Length</tt> file "
			+ "for the original R script.</li></ul>"
			+ "<h3>Citation</h3><p>If you use this tool please cite:<br>" + CITATION + "</p>"
			+ "<p style='color:gray'>Original macro: Guilherme Oliveira Barbosa and Thomas B. Kornberg, UCSF.</p>"
			+ "</body></html>";
	}

	public static void show(Frame owner) {
		final JDialog d = new JDialog(owner, "Cytoneme Analyzer - Help", false);
		JEditorPane pane = new JEditorPane("text/html", html());
		pane.setEditable(false);
		pane.setCaretPosition(0);
		pane.addHyperlinkListener(e -> {
			if (e.getEventType() == HyperlinkEvent.EventType.ACTIVATED && e.getURL() != null) {
				try {
					ij.IJ.runPlugIn("ij.plugin.BrowserLauncher", e.getURL().toString());
				} catch (Throwable ignored) {
					// no browser available
				}
			}
		});
		JScrollPane sp = new JScrollPane(pane);
		sp.setPreferredSize(new Dimension(560, 620));
		JPanel south = new JPanel();
		JButton close = new JButton("Close");
		close.addActionListener(e -> d.dispose());
		south.add(close);
		d.getContentPane().add(sp, BorderLayout.CENTER);
		d.getContentPane().add(south, BorderLayout.SOUTH);
		d.pack();
		d.setLocationRelativeTo(owner);
		d.setVisible(true);
	}
}
