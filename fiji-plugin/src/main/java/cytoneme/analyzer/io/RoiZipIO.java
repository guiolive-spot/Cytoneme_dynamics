package cytoneme.analyzer.io;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import cytoneme.analyzer.model.Trace;
import ij.gui.Roi;
import ij.io.RoiDecoder;
import ij.io.RoiEncoder;

/**
 * Writes/reads the traces as a RoiManager-compatible zip (one {@code .roi}
 * entry per trace, named {@code <ID>-f<frame>}).
 */
public final class RoiZipIO {
	private RoiZipIO() {}

	public static void write(File file, List<Trace> traces) throws IOException {
		File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
		ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)));
		try {
			Map<String, Integer> used = new HashMap<String, Integer>();
			for (Trace t : traces) {
				if (t.roi == null || t.roiApproximate) continue;
				Roi r = (Roi) t.roi.clone();
				String name = t.roiName();
				Integer n = used.get(name);
				used.put(name, n == null ? 1 : n + 1);
				if (n != null) name = name + "-" + n;
				r.setName(name);
				byte[] bytes = RoiEncoder.saveAsByteArray(r);
				if (bytes == null) continue;
				zos.putNextEntry(new ZipEntry(name + ".roi"));
				zos.write(bytes);
				zos.closeEntry();
			}
		} finally {
			zos.close();
		}
		FileUtil.replace(tmp, file);
	}

	/** Reads all ROIs keyed by entry name (without the {@code .roi} suffix). */
	public static Map<String, Roi> read(File file) throws IOException {
		Map<String, Roi> out = new HashMap<String, Roi>();
		ZipInputStream zis = new ZipInputStream(new FileInputStream(file));
		try {
			ZipEntry e;
			while ((e = zis.getNextEntry()) != null) {
				String name = e.getName();
				if (!name.endsWith(".roi")) continue;
				byte[] bytes = readAll(zis);
				String base = name.substring(0, name.length() - 4);
				Roi roi = new RoiDecoder(bytes, base).getRoi();
				if (roi != null) out.put(base, roi);
			}
		} finally {
			zis.close();
		}
		return out;
	}

	/** Attaches ROIs from {@link #read} to the matching traces (by ID and frame). Returns the number matched. */
	public static int attach(List<Trace> traces, Map<String, Roi> rois) {
		int n = 0;
		for (Trace t : traces) {
			Roi r = rois.get(t.roiName());
			if (r != null) {
				t.roi = r;
				t.roiApproximate = false;
				n++;
			}
		}
		return n;
	}

	private static byte[] readAll(InputStream in) throws IOException {
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		byte[] buf = new byte[8192];
		int n;
		while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
		return bos.toByteArray();
	}
}
