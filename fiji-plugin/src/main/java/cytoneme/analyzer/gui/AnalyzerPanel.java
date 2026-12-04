package cytoneme.analyzer.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableRowSorter;

import cytoneme.analyzer.Version;
import cytoneme.analyzer.image.ImageNav;
import cytoneme.analyzer.image.ImagePrep;
import cytoneme.analyzer.io.CsvIO;
import cytoneme.analyzer.io.LegacyIO;
import cytoneme.analyzer.io.Num;
import cytoneme.analyzer.io.RoiZipIO;
import cytoneme.analyzer.measure.TraceMeasurer;
import cytoneme.analyzer.model.CytonemeSession;
import cytoneme.analyzer.model.SessionSettings;
import cytoneme.analyzer.model.Trace;
import ij.IJ;
import ij.ImageListener;
import ij.ImagePlus;
import ij.WindowManager;
import ij.gui.ImageCanvas;
import ij.gui.ImageWindow;
import ij.gui.Line;
import ij.gui.Overlay;
import ij.gui.PointRoi;
import ij.gui.PolygonRoi;
import ij.gui.Roi;
import ij.gui.RoiListener;
import ij.gui.Toolbar;
import ij.io.DirectoryChooser;
import ij.io.OpenDialog;
import ij.io.SaveDialog;
import ij.measure.Calibration;

/**
 * The single, non-modal control panel. It is bound to one image at a time and
 * translates ImageJ selection events into rows of the {@link CytonemeSession}.
 *
 * <p>All model/IO logic lives in the model, io and measure packages; this
 * class only wires widgets and ImageJ listeners to them.</p>
 */
public class AnalyzerPanel extends JFrame implements CytonemeSession.Listener, RoiListener, ImageListener {

	private static final long serialVersionUID = 1L;

	/** What to do when the current ID already has a trace on the current frame. */
	public enum DuplicatePolicy { ASK, REPLACE, CANCEL }

	private static AnalyzerPanel instance;

	// ---------------------------------------------------------------- state
	private ImagePlus imp;
	private ImageCanvas canvas;
	private ImageWindow window;
	private CytonemeSession session = new CytonemeSession();
	private Overlay baseOverlay;
	private File saveDirOverride;
	private boolean askedForFolder;
	private final OverlayBuilder overlayBuilder = new OverlayBuilder();
	private final Map<Roi, Boolean> recorded = new IdentityHashMap<Roi, Boolean>();
	private DuplicatePolicy duplicatePolicy = DuplicatePolicy.ASK;
	private boolean promptForExistingSession = true;
	private boolean updatingFields;
	private boolean updatingSelection;
	private String lastSaveMessage = "";
	private int lastFrameShown = -1;

	// mouse gesture tracking
	private int gesture;
	private int recordedGesture = -1;
	private boolean mouseDown;
	private long lastReleaseTime;
	private Roi roiAtPress;
	private int pressX, pressY;

	// key handling
	private final KeyListener keyDispatcher = new KeyDispatcher();
	private KeyListener[] canvasKeyListeners = new KeyListener[0];
	private KeyListener[] windowKeyListeners = new KeyListener[0];
	private final MouseAdapter canvasMouse = new CanvasMouse();

	// --------------------------------------------------------------- widgets
	private final JLabel imageLabel = new JLabel("No image");
	private final JButton bindButton = new JButton("Use active image");
	private final JButton projectButton = new JButton("Max-project Z (per time point)");
	private final JButton slicesButton = new JButton("Treat slices as frames");
	private final JTextField groupField = new JTextField(12);
	private final JTextField sampleField = new JTextField(4);
	private final JTextField intervalField = new JTextField(6);
	private final JComboBox<String> timeUnitBox = new JComboBox<String>(SessionSettings.TIME_UNITS);
	private final JTextField pixelField = new JTextField(8);
	private final JComboBox<String> unitBox = new JComboBox<String>(new String[] {"pixel", "nm", "um", "mm", "cm"});
	private final JRadioButton dynamicRadio = new JRadioButton("Dynamic (time-lapse)", true);
	private final JRadioButton staticRadio = new JRadioButton("Static");
	private final JCheckBox autoRecordBox = new JCheckBox("Record on mouse release", true);
	private final JCheckBox autoAdvanceBox = new JCheckBox("Advance frame after record", true);
	private final JCheckBox smoothBox = new JCheckBox("Smooth freehand traces (spline fit)", false);
	private final JCheckBox ghostBox = new JCheckBox("Ghost of previous frame", true);
	private final JCheckBox showAllBox = new JCheckBox("Show all frames", false);
	private final JCheckBox labelsBox = new JCheckBox("ID labels", true);
	private final JLabel currentIdLabel = new JLabel("C001");
	private final JLabel frameLabel = new JLabel("Frame -");
	private final JButton newButton = new JButton("New cytoneme (c)");
	private final JButton continueButton = new JButton("Continue selected");
	private final JButton recordButton = new JButton("Record (Enter)");
	private final JButton absentButton = new JButton("Absent (0)");
	private final JButton deleteButton = new JButton("Delete selected");
	private final JButton undoButton = new JButton("Undo");
	private final JButton loadButton = new JButton("Load session...");
	private final JButton legacyButton = new JButton("Export legacy...");
	private final JButton importButton = new JButton("Import legacy...");
	private final JButton helpButton = new JButton("Help");
	private final JLabel statusLabel = new JLabel(" ");
	private final TraceTableModel tableModel = new TraceTableModel();
	private final JTable table = new JTable(tableModel);
	private final Timer pollTimer;

	// ----------------------------------------------------------- singleton

	public static synchronized AnalyzerPanel getInstance() {
		if (instance == null || !instance.isDisplayable()) instance = new AnalyzerPanel();
		return instance;
	}

	/** The open panel, or null. */
	public static synchronized AnalyzerPanel getOpenInstance() {
		return instance != null && instance.isDisplayable() ? instance : null;
	}

	private AnalyzerPanel() {
		super("Cytoneme Analyzer " + Version.VERSION);
		setDefaultCloseOperation(DISPOSE_ON_CLOSE);
		buildUi();
		session.addListener(this);
		Roi.addRoiListener(this);
		ImagePlus.addImageListener(this);
		pollTimer = new Timer(300, e -> poll());
		pollTimer.start();
		addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosed(WindowEvent e) {
				shutdown();
			}
		});
		refreshAll();
	}

	private void shutdown() {
		pollTimer.stop();
		unbind();
		Roi.removeRoiListener(this);
		ImagePlus.removeImageListener(this);
		synchronized (AnalyzerPanel.class) {
			if (instance == this) instance = null;
		}
	}

	// ================================================================== UI

	private void buildUi() {
		JPanel root = new JPanel(new BorderLayout(4, 4));
		root.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

		JPanel top = new JPanel();
		top.setLayout(new javax.swing.BoxLayout(top, javax.swing.BoxLayout.Y_AXIS));

		// image row
		JPanel img = titled("Image");
		img.setLayout(new BorderLayout(4, 2));
		imageLabel.setFont(imageLabel.getFont().deriveFont(Font.BOLD));
		img.add(imageLabel, BorderLayout.CENTER);
		img.add(bindButton, BorderLayout.EAST);
		JPanel prep = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
		prep.add(projectButton);
		prep.add(slicesButton);
		img.add(prep, BorderLayout.SOUTH);
		top.add(img);

		// settings
		JPanel set = titled("Experiment");
		set.setLayout(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(2, 3, 2, 3);
		c.anchor = GridBagConstraints.WEST;
		c.fill = GridBagConstraints.HORIZONTAL;
		addRow(set, c, 0, "Group", groupField, new JLabel("Sample"), sampleField);
		addRow(set, c, 1, "Frame interval", intervalField, timeUnitBox, null);
		unitBox.setEditable(true);
		addRow(set, c, 2, "Pixel size", pixelField, unitBox, null);
		ButtonGroup bg = new ButtonGroup();
		bg.add(dynamicRadio);
		bg.add(staticRadio);
		c.gridx = 0; c.gridy = 3; c.gridwidth = 1;
		set.add(new JLabel("Mode"), c);
		JPanel modes = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
		modes.add(dynamicRadio);
		modes.add(staticRadio);
		c.gridx = 1; c.gridwidth = 3;
		set.add(modes, c);
		top.add(set);

		// options
		JPanel opt = titled("Options");
		opt.setLayout(new GridLayout(3, 2, 2, 0));
		opt.add(autoRecordBox);
		opt.add(autoAdvanceBox);
		opt.add(ghostBox);
		opt.add(showAllBox);
		opt.add(labelsBox);
		opt.add(smoothBox);
		smoothBox.setToolTipText("<html>Fit a spline through freehand/segmented traces before measuring.<br>"
				+ "Hand jitter inflates path length; off by default for comparability with the old macro.</html>");
		top.add(opt);

		// current cytoneme + record
		JPanel cur = titled("Tracing");
		cur.setLayout(new BorderLayout(4, 4));
		JPanel idp = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
		JLabel cl = new JLabel("Current:");
		idp.add(cl);
		currentIdLabel.setFont(currentIdLabel.getFont().deriveFont(Font.BOLD, 20f));
		idp.add(currentIdLabel);
		idp.add(frameLabel);
		cur.add(idp, BorderLayout.NORTH);
		JPanel b1 = new JPanel(new GridLayout(2, 2, 4, 4));
		b1.add(newButton);
		b1.add(continueButton);
		b1.add(recordButton);
		b1.add(absentButton);
		cur.add(b1, BorderLayout.CENTER);
		top.add(cur);

		root.add(top, BorderLayout.NORTH);

		// table
		table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
		table.setRowSorter(new TableRowSorter<TraceTableModel>(tableModel));
		table.setFillsViewportHeight(true);
		table.getColumnModel().getColumn(0).setCellRenderer(new IdRenderer());
		table.getColumnModel().getColumn(0).setPreferredWidth(60);
		table.getColumnModel().getColumn(6).setPreferredWidth(110);
		table.getSelectionModel().addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting()) tableSelectionChanged();
		});
		JScrollPane sp = new JScrollPane(table);
		sp.setPreferredSize(new Dimension(440, 260));
		JPanel tp = titled("Measurements");
		tp.setLayout(new BorderLayout(2, 2));
		tp.add(sp, BorderLayout.CENTER);
		JPanel b2 = new JPanel(new GridLayout(2, 3, 4, 4));
		b2.add(deleteButton);
		b2.add(undoButton);
		b2.add(helpButton);
		b2.add(loadButton);
		b2.add(importButton);
		b2.add(legacyButton);
		tp.add(b2, BorderLayout.SOUTH);
		root.add(tp, BorderLayout.CENTER);

		statusLabel.setFont(statusLabel.getFont().deriveFont(Font.PLAIN, 11f));
		root.add(statusLabel, BorderLayout.SOUTH);
		setContentPane(root);

		// actions
		bindButton.addActionListener(e -> bind(WindowManager.getCurrentImage()));
		projectButton.addActionListener(e -> maxProject());
		slicesButton.addActionListener(e -> treatSlicesAsFrames());
		newButton.addActionListener(e -> newCytoneme());
		continueButton.addActionListener(e -> continueSelected());
		recordButton.addActionListener(e -> recordCurrentSelection());
		absentButton.addActionListener(e -> recordAbsent());
		deleteButton.addActionListener(e -> deleteSelected());
		undoButton.addActionListener(e -> undo());
		loadButton.addActionListener(e -> loadSessionDialog());
		importButton.addActionListener(e -> importLegacyDialog());
		legacyButton.addActionListener(e -> exportLegacyDialog());
		helpButton.addActionListener(e -> HelpDialog.show(this));
		newButton.setMnemonic(KeyEvent.VK_N);
		recordButton.setMnemonic(KeyEvent.VK_R);
		undoButton.setMnemonic(KeyEvent.VK_U);

		for (JTextField f : new JTextField[] {groupField, sampleField, intervalField, pixelField}) {
			f.addActionListener(e -> fieldsChanged());
			f.addFocusListener(new FocusAdapter() {
				@Override
				public void focusLost(FocusEvent e) {
					fieldsChanged();
				}
			});
		}
		timeUnitBox.addActionListener(e -> fieldsChanged());
		unitBox.addActionListener(e -> fieldsChanged());
		dynamicRadio.addActionListener(e -> fieldsChanged());
		staticRadio.addActionListener(e -> fieldsChanged());
		ghostBox.addActionListener(e -> rebuildOverlay());
		showAllBox.addActionListener(e -> rebuildOverlay());
		labelsBox.addActionListener(e -> rebuildOverlay());
		pack();
	}

	private static JPanel titled(String title) {
		JPanel p = new JPanel();
		p.setBorder(BorderFactory.createTitledBorder(title));
		return p;
	}

	private static void addRow(JPanel p, GridBagConstraints c, int row, String label, Component a, Component b, Component d) {
		c.gridy = row;
		c.gridwidth = 1;
		c.gridx = 0; c.weightx = 0;
		p.add(new JLabel(label), c);
		c.gridx = 1; c.weightx = 1;
		p.add(a, c);
		c.weightx = 0;
		if (b != null) { c.gridx = 2; p.add(b, c); }
		if (d != null) { c.gridx = 3; p.add(d, c); }
	}

	// ============================================================ binding

	public ImagePlus getImage() {
		return imp;
	}

	public CytonemeSession getSession() {
		return session;
	}

	/** Binds the panel to an image: fills fields from its calibration and attaches listeners. */
	public void bind(ImagePlus newImp) {
		if (newImp == null) {
			IJ.showMessage("Cytoneme Analyzer", "Please open an image (time-lapse or static) first.");
			return;
		}
		if (newImp == imp) {
			attachListeners();
			refreshAll();
			return;
		}
		unbind();
		imp = newImp;
		baseOverlay = imp.getOverlay() == null ? null : imp.getOverlay().duplicate();
		saveDirOverride = null;
		askedForFolder = false;
		recorded.clear();
		session.removeListener(this);
		session = new CytonemeSession();
		session.addListener(this);
		session.setSettingsSilently(settingsFromImage(imp));
		writeFieldsFromSettings(session.getSettings());
		attachListeners();
		placeNextToImage();
		refreshAll();
		status("Bound to " + imp.getTitle() + ". Trace base → tip with a line tool.");
		if (promptForExistingSession) offerResume();
	}

	/** Default settings derived from the image title and calibration. */
	static SessionSettings settingsFromImage(ImagePlus imp) {
		SessionSettings s = new SessionSettings();
		s.imageTitle = imp.getTitle();
		String base = imp.getTitle().replaceFirst("\\.[A-Za-z0-9]{1,5}$", "");
		Matcher m = Pattern.compile("^(.*)_Sample_([^_]+)$").matcher(base.replaceFirst("^MAX_", ""));
		if (m.matches()) {
			s.group = m.group(1);
			s.sample = m.group(2);
		} else {
			s.group = base;
			s.sample = "1";
		}
		Calibration cal = imp.getCalibration();
		s.frameInterval = cal.frameInterval > 0 ? cal.frameInterval : 1.0;
		s.timeUnit = SessionSettings.normalizeTimeUnit(cal.getTimeUnit());
		s.pixelSize = cal.pixelWidth > 0 ? cal.pixelWidth : 1.0;
		s.unit = SessionSettings.normalizeUnit(cal.getUnit());
		s.dynamic = ImageNav.isTimeLapse(imp);
		return s;
	}

	private void attachListeners() {
		if (imp == null) return;
		ImageWindow w = imp.getWindow();
		ImageCanvas c = imp.getCanvas();
		if (c == canvas && w == window) return;
		detachListeners();
		canvas = c;
		window = w;
		if (canvas != null) {
			// our listener must run before ImageCanvas' own, so that mousePressed sees the
			// selection as it was *before* ImageJ starts a new one
			java.awt.event.MouseListener[] ml = canvas.getMouseListeners();
			for (java.awt.event.MouseListener l : ml) canvas.removeMouseListener(l);
			canvas.addMouseListener(canvasMouse);
			for (java.awt.event.MouseListener l : ml) canvas.addMouseListener(l);
			canvasKeyListeners = canvas.getKeyListeners();
			for (KeyListener k : canvasKeyListeners) canvas.removeKeyListener(k);
			canvas.addKeyListener(keyDispatcher);
		}
		if (window != null) {
			windowKeyListeners = window.getKeyListeners();
			for (KeyListener k : windowKeyListeners) window.removeKeyListener(k);
			window.addKeyListener(keyDispatcher);
		}
	}

	private void detachListeners() {
		if (canvas != null) {
			canvas.removeMouseListener(canvasMouse);
			canvas.removeKeyListener(keyDispatcher);
			for (KeyListener k : canvasKeyListeners) canvas.addKeyListener(k);
		}
		if (window != null) {
			window.removeKeyListener(keyDispatcher);
			for (KeyListener k : windowKeyListeners) window.addKeyListener(k);
		}
		canvasKeyListeners = new KeyListener[0];
		windowKeyListeners = new KeyListener[0];
		canvas = null;
		window = null;
	}

	private void unbind() {
		detachListeners();
	}

	private void placeNextToImage() {
		ImageWindow w = imp == null ? null : imp.getWindow();
		if (w == null || isVisible() && getX() != 0) return;
		Rectangle r = w.getBounds();
		Rectangle screen = w.getGraphicsConfiguration().getBounds();
		int x = r.x + r.width + 8;
		if (x + getWidth() > screen.x + screen.width) x = Math.max(screen.x, screen.x + screen.width - getWidth());
		setLocation(x, Math.max(screen.y, r.y));
	}

	private void offerResume() {
		File csv = csvFile(false);
		if (csv == null || !csv.exists()) return;
		int r = JOptionPane.showConfirmDialog(this, "A session file already exists for this image:\n" + csv.getPath()
				+ "\n\nLoad it and continue measuring?\n(No = start a new session; the file will be overwritten "
				+ "when you record.)", "Cytoneme Analyzer", JOptionPane.YES_NO_OPTION);
		if (r == JOptionPane.YES_OPTION) loadSession(csv);
	}

	// ======================================================= settings I/O

	private void writeFieldsFromSettings(SessionSettings s) {
		updatingFields = true;
		try {
			groupField.setText(s.group);
			sampleField.setText(s.sample);
			intervalField.setText(Num.fmt(s.frameInterval, 6));
			timeUnitBox.setSelectedItem(s.timeUnit);
			pixelField.setText(Num.fmt(s.pixelSize, 8));
			unitBox.setSelectedItem(s.unit);
			dynamicRadio.setSelected(s.dynamic);
			staticRadio.setSelected(!s.dynamic);
		} finally {
			updatingFields = false;
		}
	}

	private SessionSettings readFieldsToSettings() {
		SessionSettings s = session.getSettings().copy();
		s.group = groupField.getText().trim();
		s.sample = sampleField.getText().trim();
		double fi = Num.parse(intervalField.getText());
		if (fi > 0) s.frameInterval = fi;
		s.timeUnit = String.valueOf(timeUnitBox.getSelectedItem());
		double ps = Num.parse(pixelField.getText());
		if (ps > 0) s.pixelSize = ps;
		Object u = unitBox.getSelectedItem();
		s.unit = SessionSettings.normalizeUnit(u == null ? "pixel" : u.toString());
		s.dynamic = dynamicRadio.isSelected();
		if (imp != null) s.imageTitle = imp.getTitle();
		return s;
	}

	private void fieldsChanged() {
		if (updatingFields) return;
		SessionSettings old = session.getSettings();
		SessionSettings s = readFieldsToSettings();
		writeFieldsFromSettings(s); // normalise invalid input
		boolean calChanged = old.frameInterval != s.frameInterval || !old.timeUnit.equals(s.timeUnit)
				|| old.pixelSize != s.pixelSize || !old.unit.equals(s.unit);
		session.updateSettings(s);
		if (calChanged) writeCalibration(s);
	}

	/**
	 * Programmatic equivalent of editing the Experiment fields (for scripts and
	 * tests): updates the widgets, the session and the image calibration.
	 */
	public void applySettings(SessionSettings s) {
		writeFieldsFromSettings(s);
		fieldsChanged();
	}

	/** Pushes frame interval / pixel size back to the image calibration. */
	private void writeCalibration(SessionSettings s) {
		if (imp == null) return;
		Calibration cal = imp.getCalibration();
		cal.frameInterval = s.frameInterval;
		cal.setTimeUnit(s.timeUnit);
		cal.pixelWidth = s.pixelSize;
		cal.pixelHeight = s.pixelSize;
		cal.setUnit(s.unit);
		imp.setCalibration(cal);
		imp.repaintWindow();
	}

	// ============================================================ actions

	public void newCytoneme() {
		String id = session.newCytoneme();
		status("New cytoneme " + id);
		refreshIdLabel();
		rebuildOverlay();
	}

	public void continueCytoneme(String id) {
		session.continueCytoneme(id);
		status("Continuing " + id);
	}

	private void continueSelected() {
		List<Trace> sel = selectedTraces();
		if (sel.isEmpty()) {
			status("Select a row of the cytoneme you want to continue.");
			return;
		}
		Trace t = sel.get(0);
		continueCytoneme(t.id);
		// jump to the frame after its last trace
		if (imp != null && session.getSettings().dynamic) {
			List<Trace> all = session.tracesOf(t.id);
			int last = all.get(all.size() - 1).frame;
			ImageNav.gotoFrame(imp, Math.min(ImageNav.frameCount(imp), last + 1));
		}
	}

	/** Records whatever selection is on the image (Enter / Record button). */
	public boolean recordCurrentSelection() {
		if (imp == null) {
			status("No image bound.");
			return false;
		}
		Roi roi = imp.getRoi();
		if (roi == null) {
			status("Nothing to record: draw a line (or click once for an absent cytoneme).");
			return false;
		}
		return recordRoi(roi);
	}

	/** Records Length 0 at the current base of the current cytoneme (or at the selection/point). */
	public boolean recordAbsent() {
		if (imp == null) return false;
		double x, y;
		Roi roi = imp.getRoi();
		List<Trace> prev = session.tracesOf(session.getCurrentId());
		if (roi != null) {
			Rectangle b = roi.getBounds();
			if (roi.isLine()) {
				ij.process.FloatPolygon fp = roi.getFloatPolygon();
				x = fp.xpoints[0];
				y = fp.ypoints[0];
			} else {
				x = b.x;
				y = b.y;
			}
		} else if (!prev.isEmpty() && session.getSettings().dynamic) {
			Trace near = prev.get(0);
			int f = ImageNav.frameOf(imp);
			for (Trace t : prev) if (Math.abs(t.frame - f) < Math.abs(near.frame - f)) near = t;
			x = near.xi;
			y = near.yi;
		} else {
			status("Click the base position first (or draw a line), then press Absent.");
			return false;
		}
		return recordPoint(x, y);
	}

	/** Records a zero-length trace at (x, y) (single click). */
	public boolean recordPoint(double x, double y) {
		return recordRoi(new PointRoi(x, y));
	}

	/**
	 * The single record path used by the RoiListener, the mouse listener, the
	 * Enter key and the Record button.
	 */
	public boolean recordRoi(Roi roi) {
		if (imp == null || roi == null) return false;
		if (recorded.containsKey(roi)) return false;
		if (!TraceMeasurer.isRecordable(roi)) {
			status("Use a line tool (freehand, segmented or straight line) or click a point.");
			return false;
		}
		if (roi instanceof PolygonRoi && roi.getState() == Roi.CONSTRUCTING) return false;
		if (roi.getImage() != null && roi.getImage() != imp) return false;

		SessionSettings s = session.getSettings();
		int frame = ImageNav.frameOf(imp);
		int channel = ImageNav.channelOf(imp);
		TraceMeasurer.Result res = TraceMeasurer.measure(imp, roi, smoothBox.isSelected());
		String id = s.dynamic ? session.getCurrentId() : null;

		int dup = id == null ? -1 : session.findRow(id, frame);
		if (dup >= 0) {
			DuplicatePolicy p = duplicatePolicy;
			if (p == DuplicatePolicy.ASK) {
				Object[] options = {"Replace", "Cancel"};
				int r = JOptionPane.showOptionDialog(this,
						id + " already has a trace on frame " + frame + ".\nReplace it with the new trace?\n\n"
						+ "(Tip: press 'c' first to start a new cytoneme.)",
						"Cytoneme Analyzer", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE,
						null, options, options[0]);
				p = r == 0 ? DuplicatePolicy.REPLACE : DuplicatePolicy.CANCEL;
			}
			if (p == DuplicatePolicy.CANCEL) {
				status("Not recorded (" + id + " already measured on frame " + frame + ").");
				return false;
			}
		}
		if (id == null) id = session.allocateId(); // static: every trace is a new structure
		Trace t = session.createTrace(id, frame, channel, res.measurement);
		Roi stored = (Roi) res.storedRoi.clone();
		stored.setName(t.roiName());
		stored.setImage(null);
		ImageNav.setRoiFrame(stored, imp, frame);
		t.roi = stored;

		recorded.put(roi, Boolean.TRUE);
		recordedGesture = gesture;
		int row;
		if (dup >= 0) {
			session.replace(dup, t);
			row = dup;
		} else {
			row = session.add(t);
		}
		if (imp.getRoi() == roi || imp.getRoi() instanceof PointRoi) imp.deleteRoi();
		status(String.format(java.util.Locale.ROOT, "%s %s frame %d: L = %s %s%s", dup >= 0 ? "Replaced" : "Recorded",
				id, frame, Num.fmt(t.length, 3), t.unit, t.isAbsent() ? " (absent)" : "")
				+ "  " + lastSaveMessage);
		selectRow(row);
		if (s.dynamic && autoAdvanceBox.isSelected()) ImageNav.advance(imp);
		refreshFrameLabel();
		return true;
	}

	public void deleteSelected() {
		int[] rows = selectedModelRows();
		if (rows.length == 0) {
			status("Select one or more rows to delete.");
			return;
		}
		session.delete(rows);
		status("Deleted " + rows.length + " row(s). Undo restores them.");
	}

	public void undo() {
		String label = session.undoLabel();
		if (session.undo()) {
			writeFieldsFromSettings(session.getSettings());
			status("Undone: " + label);
		} else {
			status("Nothing to undo.");
		}
	}

	/** "Max-project Z (per time point)": projects, shows and binds the result. */
	public void maxProject() {
		if (imp == null) return;
		String dir = ImagePrep.directoryOf(imp);
		ImagePlus proj = ImagePrep.maxProjectZ(imp, true);
		if (proj == null) {
			IJ.error("Cytoneme Analyzer", "Projection failed.");
			return;
		}
		bind(proj);
		if (dir != null) saveDirOverride = new File(dir);
		status("Using max projection " + proj.getTitle() + " (files are saved next to the original image).");
	}

	/** "Treat slices as frames": relabels Z as T in place. */
	public void treatSlicesAsFrames() {
		if (imp == null) return;
		ImagePrep.slicesToFrames(imp);
		attachListeners();
		SessionSettings s = session.getSettings().copy();
		s.dynamic = true;
		session.updateSettings(s);
		writeFieldsFromSettings(s);
		refreshAll();
		status("Slices relabelled as time frames (" + imp.getNFrames() + " frames).");
	}

	// ========================================================== save/load

	public void setSaveDirectory(File dir) {
		saveDirOverride = dir;
	}

	public void setDuplicatePolicy(DuplicatePolicy p) {
		duplicatePolicy = p;
	}

	public void setPromptForExistingSession(boolean b) {
		promptForExistingSession = b;
	}

	public JCheckBox getAutoAdvanceBox() { return autoAdvanceBox; }
	public JCheckBox getShowAllBox() { return showAllBox; }
	public JCheckBox getSmoothBox() { return smoothBox; }
	public JTable getTable() { return table; }

	/** Directory for the output files; may ask the user once if the image is not on disk. */
	public File saveDirectory(boolean ask) {
		if (saveDirOverride != null) return saveDirOverride;
		if (imp == null) return null;
		String d = ImagePrep.directoryOf(imp);
		if (d != null) return new File(d);
		if (!ask || askedForFolder) return null;
		askedForFolder = true;
		DirectoryChooser dc = new DirectoryChooser("Image is not saved - choose a folder for the measurements");
		String chosen = dc.getDirectory();
		if (chosen == null) return null;
		saveDirOverride = new File(chosen);
		return saveDirOverride;
	}

	public File csvFile(boolean ask) {
		File dir = saveDirectory(ask);
		return dir == null ? null : new File(dir, session.getSettings().baseName() + ".csv");
	}

	public File zipFile(boolean ask) {
		File dir = saveDirectory(ask);
		return dir == null ? null : new File(dir, session.getSettings().baseName() + "_rois.zip");
	}

	private void autosave() {
		if (imp == null) return;
		File csv = csvFile(true);
		if (csv == null) {
			lastSaveMessage = "[not saved: no folder]";
			return;
		}
		if (session.size() == 0 && !csv.exists()) return;
		try {
			CsvIO.write(csv, session.getTraces());
			RoiZipIO.write(zipFile(false), session.getTraces());
			lastSaveMessage = "[saved " + csv.getName() + "]";
		} catch (IOException e) {
			lastSaveMessage = "[SAVE FAILED: " + e.getMessage() + "]";
			IJ.log("Cytoneme Analyzer: could not save " + csv + ": " + e);
		}
	}

	public void loadSessionDialog() {
		if (imp == null) bind(WindowManager.getCurrentImage());
		if (imp == null) return;
		File dir = saveDirectory(false);
		OpenDialog.setDefaultDirectory(dir == null ? null : dir.getPath());
		OpenDialog od = new OpenDialog("Load Cytoneme Analyzer session (CSV) or legacy file");
		if (od.getFileName() == null) return;
		loadSession(new File(od.getDirectory(), od.getFileName()));
	}

	/** Loads a v2 CSV (plus its _rois.zip when present) or a legacy macro file. */
	public boolean loadSession(File f) {
		try {
			if (!LegacyIO.looksLikeV2(f)) return importLegacy(f);
			List<Trace> traces = CsvIO.read(f);
			File zip = new File(f.getParentFile(), f.getName().replaceFirst("\\.csv$", "") + "_rois.zip");
			int matched = 0;
			if (zip.exists()) matched = RoiZipIO.attach(traces, RoiZipIO.read(zip));
			for (Trace t : traces) if (t.roi == null) t.roiApproximate = true;
			SessionSettings s = session.getSettings().copy();
			if (!traces.isEmpty()) {
				Trace first = traces.get(0);
				s.group = first.group;
				s.sample = first.sample;
				s.dynamic = first.isDynamic();
				s.timeUnit = SessionSettings.normalizeTimeUnit(first.timeUnit);
				if (first.pixelSize > 0) s.pixelSize = first.pixelSize;
				s.unit = first.unit;
				for (Trace t : traces) {
					if (t.frame > 1 && t.time > 0) {
						s.frameInterval = t.time / (t.frame - 1);
						break;
					}
				}
			}
			if (f.getParentFile() != null && saveDirectory(false) == null) saveDirOverride = f.getParentFile();
			session.setSettingsSilently(s);
			writeFieldsFromSettings(s);
			writeCalibration(s);
			recorded.clear();
			session.load(traces);
			String next = session.newCytoneme();
			status("Loaded " + traces.size() + " rows from " + f.getName() + " (" + matched
					+ " traces with ROIs). Next new ID: " + next);
			return true;
		} catch (IOException e) {
			IJ.error("Cytoneme Analyzer", "Could not load " + f + ":\n" + e.getMessage());
			return false;
		}
	}

	public void importLegacyDialog() {
		if (imp == null) bind(WindowManager.getCurrentImage());
		if (imp == null) return;
		OpenDialog od = new OpenDialog("Import legacy Cytoneme.ijm data file");
		if (od.getFileName() == null) return;
		File csv = csvFile(false);
		if (session.size() > 0 || (csv != null && csv.exists())) {
			int r = JOptionPane.showConfirmDialog(this, "Importing replaces the current session"
					+ (session.size() > 0 ? " (" + session.size() + " rows)" : "")
					+ (csv != null && csv.exists() ? "\nand overwrites " + csv.getName() : "")
					+ ".\n\nTip: change Group/Sample first to write to a different file.\nContinue?",
					"Cytoneme Analyzer", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
			if (r != JOptionPane.OK_OPTION) return;
		}
		importLegacy(new File(od.getDirectory(), od.getFileName()));
	}

	/** Imports a legacy macro file into the current session (replacing it). */
	public boolean importLegacy(File f) {
		try {
			SessionSettings s = readFieldsToSettings();
			double interval = imp != null && imp.getCalibration().frameInterval > 0
					? imp.getCalibration().frameInterval : Double.NaN;
			LegacyIO.Result r = LegacyIO.read(f, interval, s);
			if (r.traces.isEmpty()) {
				IJ.error("Cytoneme Analyzer", "No measurements found in " + f.getName());
				return false;
			}
			for (Trace t : r.traces) {
				t.roiApproximate = true; // overlay shows a straight base-tip line
			}
			s.dynamic = r.dynamic;
			if (r.dynamic && r.frameInterval > 0) s.frameInterval = r.frameInterval;
			session.setSettingsSilently(s);
			writeFieldsFromSettings(s);
			recorded.clear();
			session.load(r.traces);
			session.newCytoneme();
			status("Imported " + r.traces.size() + " legacy rows" + (r.intervalInferred
					? " (frame interval inferred: " + Num.fmt(r.frameInterval, 6) + ")" : "") + ". " + lastSaveMessage);
			return true;
		} catch (IOException e) {
			IJ.error("Cytoneme Analyzer", "Could not import " + f + ":\n" + e.getMessage());
			return false;
		}
	}

	public void exportLegacyDialog() {
		if (session.size() == 0) {
			status("Nothing to export.");
			return;
		}
		File dir = saveDirectory(true);
		SaveDialog sd = new SaveDialog("Export legacy (macro) file", dir == null ? null : dir.getPath(),
				session.getSettings().baseName() + "_legacy", ".txt");
		if (sd.getFileName() == null) return;
		File out = new File(sd.getDirectory(), sd.getFileName());
		try {
			LegacyIO.write(out, session.getTraces(), session.getSettings().dynamic);
			status("Legacy file written: " + out.getName());
		} catch (IOException e) {
			IJ.error("Cytoneme Analyzer", "Could not write " + out + ":\n" + e.getMessage());
		}
	}

	// ============================================================ refresh

	@Override
	public void sessionChanged(CytonemeSession s) {
		autosave();
		tableModel.fireTableDataChanged();
		refreshHeaders();
		refreshIdLabel();
		undoButton.setEnabled(session.canUndo());
		rebuildOverlay();
	}

	private void refreshAll() {
		boolean has = imp != null;
		imageLabel.setText(has ? shorten(imp.getTitle(), 40) + "  (" + dimText(imp) + ")" : "No image - open one and click →");
		projectButton.setVisible(has && imp.getNSlices() > 1);
		slicesButton.setVisible(has && ImageNav.slicesAmbiguous(imp));
		for (Component c : new Component[] {newButton, continueButton, recordButton, absentButton, deleteButton,
				loadButton, importButton, legacyButton}) {
			c.setEnabled(has);
		}
		undoButton.setEnabled(session.canUndo());
		tableModel.fireTableDataChanged();
		refreshHeaders();
		refreshIdLabel();
		refreshFrameLabel();
		rebuildOverlay();
	}

	/** Column titles include the time/length units, which can change. */
	private void refreshHeaders() {
		for (int i = 0; i < table.getColumnModel().getColumnCount(); i++) {
			javax.swing.table.TableColumn col = table.getColumnModel().getColumn(i);
			col.setHeaderValue(tableModel.getColumnName(col.getModelIndex()));
		}
		table.getTableHeader().repaint();
	}

	private static String dimText(ImagePlus imp) {
		StringBuilder sb = new StringBuilder();
		sb.append(imp.getWidth()).append('×').append(imp.getHeight());
		if (imp.getNChannels() > 1) sb.append(", C=").append(imp.getNChannels());
		if (imp.getNSlices() > 1) sb.append(", Z=").append(imp.getNSlices());
		if (imp.getNFrames() > 1) sb.append(", T=").append(imp.getNFrames());
		return sb.toString();
	}

	private static String shorten(String s, int n) {
		return s.length() <= n ? s : s.substring(0, n - 1) + "…";
	}

	private void refreshIdLabel() {
		String id = session.getCurrentId();
		currentIdLabel.setText(session.getSettings().dynamic ? id : "auto");
		currentIdLabel.setForeground(session.getSettings().dynamic ? IdColors.forId(id).darker() : Color.GRAY);
	}

	private void refreshFrameLabel() {
		if (imp == null) {
			frameLabel.setText("");
			return;
		}
		int f = ImageNav.frameOf(imp);
		lastFrameShown = f;
		String txt = "Frame " + f + " / " + ImageNav.frameCount(imp);
		if (session.getSettings().dynamic && session.findRow(session.getCurrentId(), f) >= 0) {
			txt += "  ✓ measured";
		}
		if (ImageNav.channelOf(imp) > 1 || imp.getNChannels() > 1) txt += "  (C" + ImageNav.channelOf(imp) + ")";
		frameLabel.setText(txt);
	}

	public void rebuildOverlay() {
		if (imp == null) return;
		overlayBuilder.showAllFrames = showAllBox.isSelected();
		overlayBuilder.showGhost = ghostBox.isSelected();
		overlayBuilder.showLabels = labelsBox.isSelected();
		List<Trace> sel = selectedTraces();
		overlayBuilder.highlighted = sel.size() == 1 ? sel.get(0) : null;
		imp.setOverlay(overlayBuilder.build(imp, session, baseOverlay));
	}

	private void status(String msg) {
		statusLabel.setText(msg);
		IJ.showStatus(msg);
	}

	public String getStatusText() {
		return statusLabel.getText();
	}

	/** Called every 300 ms: tracks frame changes, re-created windows and closed images. */
	private void poll() {
		if (imp == null) return;
		if (imp.getWindow() == null && imp.getCanvas() == null) {
			return; // closed; imageClosed() handles it
		}
		if (imp.getCanvas() != canvas || imp.getWindow() != window) attachListeners();
		int f = ImageNav.frameOf(imp);
		if (f != lastFrameShown) refreshFrameLabel();
	}

	// ========================================================== table

	private int[] selectedModelRows() {
		int[] v = table.getSelectedRows();
		int[] m = new int[v.length];
		for (int i = 0; i < v.length; i++) m[i] = table.convertRowIndexToModel(v[i]);
		return m;
	}

	private List<Trace> selectedTraces() {
		List<Trace> out = new ArrayList<Trace>();
		for (int r : selectedModelRows()) if (r >= 0 && r < session.size()) out.add(session.get(r));
		return out;
	}

	private void selectRow(int modelRow) {
		if (modelRow < 0 || modelRow >= tableModel.getRowCount()) return;
		int v = table.convertRowIndexToView(modelRow);
		if (v < 0) return;
		updatingSelection = true;
		try {
			table.getSelectionModel().setSelectionInterval(v, v);
			table.scrollRectToVisible(table.getCellRect(v, 0, true));
		} finally {
			updatingSelection = false;
		}
		rebuildOverlay();
	}

	private void tableSelectionChanged() {
		if (updatingSelection) return;
		List<Trace> sel = selectedTraces();
		if (sel.size() == 1 && imp != null) {
			Trace t = sel.get(0);
			if (ImageNav.frameOf(imp) != t.frame) ImageNav.gotoFrame(imp, t.frame);
		}
		rebuildOverlay();
		refreshFrameLabel();
	}

	private class TraceTableModel extends AbstractTableModel {
		private static final long serialVersionUID = 1L;
		private final String[] cols = {"ID", "Frame", "Time", "Length", "Tortuosity", "Angle", "Note"};

		@Override
		public int getRowCount() {
			return session.size();
		}

		@Override
		public int getColumnCount() {
			return cols.length;
		}

		@Override
		public String getColumnName(int c) {
			if (c == 2) return "Time (" + session.getSettings().timeUnit + ")";
			if (c == 3) return "Length (" + session.getSettings().unit + ")";
			return cols[c];
		}

		@Override
		public Class<?> getColumnClass(int c) {
			switch (c) {
				case 1: return Integer.class;
				case 2: case 3: case 4: case 5: return Double.class;
				default: return String.class;
			}
		}

		@Override
		public boolean isCellEditable(int r, int c) {
			return c == 6;
		}

		@Override
		public Object getValueAt(int r, int c) {
			Trace t = session.get(r);
			switch (c) {
				case 0: return t.id;
				case 1: return t.frame;
				case 2: return round(t.time, 4);
				case 3: return round(t.length, 3);
				case 4: return t.isAbsent() || Double.isNaN(t.tortuosity) ? null : round(t.tortuosity, 3);
				case 5: return t.isAbsent() || Double.isNaN(t.angle) ? null : round(t.angle, 1);
				default: return t.note;
			}
		}

		@Override
		public void setValueAt(Object v, int r, int c) {
			if (c == 6) session.setNote(r, v == null ? "" : v.toString());
		}

		private Double round(double v, int d) {
			if (Double.isNaN(v)) return null;
			double f = Math.pow(10, d);
			return Math.round(v * f) / f;
		}
	}

	private class IdRenderer extends DefaultTableCellRenderer {
		private static final long serialVersionUID = 1L;

		@Override
		public Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int col) {
			JLabel l = (JLabel) super.getTableCellRendererComponent(t, value, sel, focus, row, col);
			String id = value == null ? "" : value.toString();
			l.setIcon(new ColorIcon(IdColors.forId(id)));
			return l;
		}
	}

	private static class ColorIcon implements javax.swing.Icon {
		private final Color color;

		ColorIcon(Color c) {
			color = c;
		}

		@Override
		public void paintIcon(Component c, java.awt.Graphics g, int x, int y) {
			g.setColor(color);
			g.fillRect(x, y + 1, 10, 10);
			g.setColor(Color.DARK_GRAY);
			g.drawRect(x, y + 1, 10, 10);
		}

		@Override
		public int getIconWidth() {
			return 12;
		}

		@Override
		public int getIconHeight() {
			return 12;
		}
	}

	// ===================================================== ImageJ events

	@Override
	public void roiModified(ImagePlus eventImp, int id) {
		if (DEBUG && eventImp == imp) debug("roiModified id=" + id + " roi=" + (eventImp == null ? null : eventImp.getRoi()));
		if (id != RoiListener.COMPLETED || eventImp == null || eventImp != imp) return;
		if (!autoRecordBox.isSelected()) return;
		final Roi roi = eventImp.getRoi();
		if (!(roi instanceof PolygonRoi) || !roi.isLine() || roi.getType() == Roi.ANGLE) return;
		// only react to user gestures on the canvas (not to ROIs set by macros/plugins)
		if (!mouseDown && System.currentTimeMillis() - lastReleaseTime > 1500) return;
		final int g = gesture;
		SwingUtilities.invokeLater(() -> {
			if (imp != null && imp.getRoi() == roi && recordedGesture != g) {
				recordRoi(roi);
			}
		});
	}

	@Override
	public void imageOpened(ImagePlus i) {
		// nothing
	}

	@Override
	public void imageClosed(ImagePlus i) {
		if (i != imp) return;
		SwingUtilities.invokeLater(() -> {
			if (i != imp) return;
			if (i.getWindow() != null && i.getWindow().isShowing()) {
				// window was only replaced (e.g. stack -> hyperstack): keep the binding
				attachListeners();
				refreshAll();
				return;
			}
			detachListeners();
			imp = null;
			refreshAll();
			status("Image closed. Measurements are saved; use Load session to resume.");
		});
	}

	@Override
	public void imageUpdated(ImagePlus i) {
		if (i == imp) SwingUtilities.invokeLater(this::refreshFrameLabel);
	}

	private class CanvasMouse extends MouseAdapter {
		@Override
		public void mousePressed(MouseEvent e) {
			if (imp == null || canvas == null) return;
			gesture++;
			mouseDown = true;
			roiAtPress = imp.getRoi();
			pressX = canvas.offScreenX(e.getX());
			pressY = canvas.offScreenY(e.getY());
		}

		@Override
		public void mouseReleased(MouseEvent e) {
			if (imp == null || canvas == null) return;
			mouseDown = false;
			lastReleaseTime = System.currentTimeMillis();
			final int g = gesture;
			final Roi pressRoi = roiAtPress;
			final double ox = canvas.offScreenXD(e.getX());
			final double oy = canvas.offScreenYD(e.getY());
			final int rx = canvas.offScreenX(e.getX());
			final int ry = canvas.offScreenY(e.getY());
			final boolean click = Math.abs(rx - pressX) <= 1 && Math.abs(ry - pressY) <= 1;
			final int tool = Toolbar.getToolId();
			final boolean popup = e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e);
			// run after ImageJ finished processing the release
			SwingUtilities.invokeLater(() -> handleRelease(g, pressRoi, ox, oy, click, tool, popup));
		}
	}

	private static final boolean DEBUG = Boolean.getBoolean("cytoneme.debug");

	private static void debug(String msg) {
		if (DEBUG) System.err.println("[cytoneme] " + msg);
	}

	private void handleRelease(int g, Roi pressRoi, double ox, double oy, boolean click, int tool, boolean popup) {
		Roi roi = imp == null ? null : imp.getRoi();
		debug("release gesture=" + g + " recorded=" + recordedGesture + " tool=" + tool + " click=" + click
				+ " pressRoi=" + pressRoi + " roi=" + roi + (roi == null ? "" : " state=" + roi.getState()));
		if (imp == null || !autoRecordBox.isSelected() || popup) return;
		if (recordedGesture == g) return; // already recorded by the RoiListener
		boolean lineTool = tool == Toolbar.LINE || tool == Toolbar.POLYLINE || tool == Toolbar.FREELINE;
		if (roi == null) {
			// a single click with a line tool: ImageJ discards the zero-length line -> "absent"
			if (lineTool && click && pressRoi == null) recordPoint(Math.floor(ox), Math.floor(oy));
			return;
		}
		if (roi == pressRoi) return; // user was moving/adjusting an existing selection
		if (roi instanceof Line && roi.getState() != Roi.CONSTRUCTING) {
			recordRoi(roi);
		} else if (roi instanceof PointRoi && tool == Toolbar.POINT) {
			recordRoi(roi);
		}
		// freehand / segmented lines are handled by roiModified(COMPLETED)
	}

	/** Intercepts 'c' and Enter on the image window; forwards everything else to ImageJ. */
	private class KeyDispatcher implements KeyListener {
		private boolean ours(KeyEvent e) {
			if (e.isControlDown() || e.isMetaDown() || e.isAltDown()) return false;
			int code = e.getKeyCode();
			char ch = e.getKeyChar();
			return code == KeyEvent.VK_ENTER || ch == '\n' || ch == '\r'
					|| (code == KeyEvent.VK_C && !e.isShiftDown()) || ch == 'c';
		}

		@Override
		public void keyPressed(KeyEvent e) {
			if (ours(e)) {
				e.consume();
				if (e.getKeyCode() == KeyEvent.VK_ENTER) {
					Roi roi = imp == null ? null : imp.getRoi();
					if (roi instanceof PolygonRoi && roi.getState() == Roi.CONSTRUCTING) {
						((PolygonRoi) roi).exitConstructingMode();
						roi = imp.getRoi();
					}
					if (roi != null) recordRoi(roi);
				} else {
					newCytoneme();
				}
				return;
			}
			for (KeyListener k : listenersFor(e)) k.keyPressed(e);
		}

		@Override
		public void keyTyped(KeyEvent e) {
			if (ours(e)) {
				e.consume();
				return;
			}
			for (KeyListener k : listenersFor(e)) k.keyTyped(e);
		}

		@Override
		public void keyReleased(KeyEvent e) {
			if (ours(e)) {
				e.consume();
				return;
			}
			for (KeyListener k : listenersFor(e)) k.keyReleased(e);
		}

		private KeyListener[] listenersFor(KeyEvent e) {
			return e.getSource() == window ? windowKeyListeners : canvasKeyListeners;
		}
	}

	/** Brings the panel to the front next to its image. */
	public void showPanel() {
		if (!isVisible()) {
			pack();
			setVisible(true);
		}
		toFront();
	}
}
