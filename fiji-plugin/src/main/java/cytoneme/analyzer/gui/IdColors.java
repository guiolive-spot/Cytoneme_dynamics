package cytoneme.analyzer.gui;

import java.awt.Color;

import cytoneme.analyzer.model.CytonemeSession;

/** Stable, distinguishable color per cytoneme ID. */
public final class IdColors {
	private IdColors() {}

	private static final Color[] PALETTE = {
		new Color(0xFF, 0x3B, 0x30), // red
		new Color(0x34, 0xC7, 0x59), // green
		new Color(0x0A, 0x84, 0xFF), // blue
		new Color(0xFF, 0xCC, 0x00), // yellow
		new Color(0xFF, 0x2D, 0xD1), // magenta
		new Color(0x00, 0xE5, 0xFF), // cyan
		new Color(0xFF, 0x95, 0x00), // orange
		new Color(0xAF, 0x7C, 0xFF), // violet
		new Color(0xB4, 0xFF, 0x3C), // lime
		new Color(0xFF, 0x8A, 0xA8), // pink
		new Color(0x5A, 0xC8, 0xC8), // teal
		new Color(0xFF, 0xFF, 0xFF), // white
	};

	public static Color forId(String id) {
		int n = CytonemeSession.parseIdNumber(id);
		int idx = n > 0 ? (n - 1) % PALETTE.length : Math.abs(id == null ? 0 : id.hashCode()) % PALETTE.length;
		return PALETTE[idx];
	}

	public static Color withAlpha(Color c, int alpha) {
		return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
	}
}
