package cytoneme.analyzer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import cytoneme.analyzer.io.CsvIO;
import cytoneme.analyzer.model.Trace;

public class CsvIOTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	static Trace sample(String group, String id, int frame, double len) {
		Trace t = new Trace();
		t.group = group;
		t.sample = "1";
		t.image = "Wild type_Sample_1.tif";
		t.mode = "dynamic";
		t.id = id;
		t.frame = frame;
		t.time = (frame - 1) * 1.05;
		t.timeUnit = "min";
		t.xi = 215; t.yi = 256.5; t.xf = 197.25; t.yf = 264;
		t.length = len;
		t.euclidean = len == 0 ? 0 : 3.8;
		t.tortuosity = len == 0 ? Double.NaN : len / 3.8;
		t.angle = len == 0 ? Double.NaN : 157.5;
		t.meanIntensity = 1234.5;
		t.channel = 2;
		t.pixelSize = 0.1988738173;
		t.unit = "um";
		t.note = "";
		return t;
	}

	@Test
	public void headerIsExactlyTheV2Format() {
		String csv = CsvIO.toString(new ArrayList<Trace>());
		assertEquals("Group,Sample,Image,Mode,CytonemeID,Frame,Time,TimeUnit,Xi,Yi,Xf,Yf,Length,Euclidean,"
				+ "Tortuosity,Angle,MeanIntensity,Channel,PixelSize,Unit,Note\n", csv);
	}

	@Test
	public void rowFormattingAndEmptyFieldsForAbsent() {
		List<Trace> l = new ArrayList<Trace>();
		l.add(sample("Wild type", "C001", 1, 0));
		l.add(sample("Wild type", "C001", 2, 4.3899));
		String[] lines = CsvIO.toString(l).split("\n");
		assertEquals("Wild type,1,Wild type_Sample_1.tif,dynamic,C001,1,0,min,215,256.5,197.25,264,0,0,,,1234.5,2,0.19887382,um,",
				lines[1]);
		assertTrue(lines[2].startsWith("Wild type,1,Wild type_Sample_1.tif,dynamic,C001,2,1.05,min,"));
		assertTrue(lines[2].contains(",4.3899,3.8,1.1552,157.5,"));
	}

	@Test
	public void roundTripWithQuoting() throws Exception {
		List<Trace> l = new ArrayList<Trace>();
		Trace a = sample("Mutant, \"strong\" allele", "C001", 1, 0);
		a.note = "line1\nline2, with comma";
		a.image = " leading space.tif";
		l.add(a);
		l.add(sample("Wild type", "C002", 5, 12.3456));
		File f = tmp.newFile("Mutant_Sample_1.csv");
		CsvIO.write(f, l);
		String raw = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
		assertTrue(raw.contains("\"Mutant, \"\"strong\"\" allele\""));
		List<Trace> back = CsvIO.read(f);
		assertEquals(2, back.size());
		Trace b = back.get(0);
		assertEquals(a.group, b.group);
		assertEquals(a.note, b.note);
		assertEquals(a.image, b.image);
		assertEquals(0.0, b.length, 0);
		assertTrue(Double.isNaN(b.tortuosity));
		assertTrue(Double.isNaN(b.angle));
		Trace c = back.get(1);
		assertEquals("C002", c.id);
		assertEquals(5, c.frame);
		assertEquals(4.2, c.time, 1e-9);
		assertEquals(12.3456, c.length, 1e-9);
		assertEquals(157.5, c.angle, 1e-9);
		assertEquals(2, c.channel);
		assertEquals(0.1988738173, c.pixelSize, 1e-8);
		assertEquals("um", c.unit);
		assertEquals(197.25, c.xf, 1e-9);
	}

	@Test
	public void readToleratesColumnOrderBomAndCrlf() throws Exception {
		String text = "﻿Length,CytonemeID,Frame,Group\r\n3.5,C004,7,\"A, B\"\r\n";
		List<Trace> l = CsvIO.read(new StringReader(text));
		assertEquals(1, l.size());
		assertEquals("C004", l.get(0).id);
		assertEquals(7, l.get(0).frame);
		assertEquals(3.5, l.get(0).length, 0);
		assertEquals("A, B", l.get(0).group);
	}

	@Test
	public void quoteRules() {
		assertEquals("plain", CsvIO.quote("plain"));
		assertEquals("Wild type", CsvIO.quote("Wild type"));
		assertEquals("\"a,b\"", CsvIO.quote("a,b"));
		assertEquals("\"say \"\"hi\"\"\"", CsvIO.quote("say \"hi\""));
	}
}
