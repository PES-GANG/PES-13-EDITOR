package editor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.zip.Deflater;

/**
 * Patches and restores fixed competition names in the game's language text tables
 * ({@code dt05_*.img} and {@code dt06.img}) either via kitserver {@code afs2fs} (preferred)
 * or directly in-place inside the vanilla {@code .img} files (zlib level 9, preserving exact
 * 2048-byte sector layout, with automatic per-entry backups in {@code editor-img-backups\}).
 *
 * <p>Covers all 23 editable competitions in {@code EDIT.bin} plus "Other European Teams".
 * See {@code docs/14-ligas-y-logos.md}.
 */
public final class LeagueText {
	// dt05_*.img {entry, item, tableType (0 = Table A, 1 = Table B)}
	private static final int[][] DT05_TARGETS = {
		{  1,  21, 0 },
		{  9,   0, 0 },
		{ 12,  21, 0 },
		{ 20,   0, 0 },
		{  8, 187, 1 },
		{ 19, 187, 1 }
	};
	private static final int DT06_FIRST = 1;
	private static final int DT06_LAST = 36;

	public static final class Result {
		public final int written;
		public final int skippedOverflow;
		public final boolean viaAfs2fs;

		Result(int written, int skippedOverflow, boolean viaAfs2fs) {
			this.written = written;
			this.skippedOverflow = skippedOverflow;
			this.viaAfs2fs = viaAfs2fs;
		}
	}

	private LeagueText() {
	}

	private static boolean isOtherEuropean(LeagueData.Entry e) {
		return e != null && e.editIndex < 0 && e.structStart == 153;
	}

	/** Table A string IDs for a competition, or null if not mapped. */
	public static int[] tableAIds(LeagueData.Entry e) {
		if (e == null) return null;
		if (isOtherEuropean(e)) return new int[] { 210 };
		if (e.editIndex < 0) {
			if (e.logoEntry == 70) return new int[] { 7 };   // KONAMI Cup
			if (e.logoEntry == 73) return new int[] { 252 }; // South American Championship
			return null;
		}
		switch (e.editIndex) {
		case 0:  return new int[] { 105 };      // English League
		case 1:  return new int[] { 134 };      // English Cup
		case 2:  return new int[] { 106 };      // Ligue 1
		case 3:  return new int[] { 135 };      // French Cup
		case 4:  return new int[] { 107 };      // PES League
		case 5:  return new int[] { 136 };      // PES Cup
		case 6:  return new int[] { 109 };      // Eredivisie
		case 7:  return new int[] { 133 };      // Dutch Cup
		case 8:  return new int[] { 108 };      // Serie A
		case 9:  return new int[] { 131 };      // Italian Cup
		case 10: return new int[] { 110 };      // Liga BBVA
		case 11: return new int[] { 132 };      // Spanish Cup
		case 12: return new int[] { 243 };      // Liga Portugal
		case 13: return new int[] { 244 };      // Portuguese Cup
		case 14: return new int[] { 250 };      // Brazilian League
		case 15: return new int[] { 251 };      // Brazilian Cup
		case 16: return new int[] { 248, 152 }; // WE League / D2 League
		case 17: return new int[] { 249, 142 }; // WE Cup / D2 Cup
		case 18: return new int[] { 3 };        // African Cup
		case 19: return new int[] { 4 };        // American Cup
		case 20: return new int[] { 5 };        // Asia-Oceanian Cup
		case 21: return new int[] { 2 };        // European Cup
		case 22: return new int[] { 1 };        // International Cup
		default: return null;
		}
	}

	/** Table B string IDs (dt05 #8/#19 item 187 and dt06 #1..36 item 0), or null if none. */
	public static int[] tableBIds(LeagueData.Entry e) {
		if (e == null) return null;
		if (e.editIndex < 0) {
			if (e.logoEntry == 70) return new int[] { 70 };  // KONAMI Cup
			if (e.logoEntry == 73) return new int[] { 115 }; // South American Championship
			return null;
		}
		switch (e.editIndex) {
		case 0:  return new int[] { 76 };      // English League
		case 1:  return new int[] { 85 };      // English Cup
		case 2:  return new int[] { 77 };      // Ligue 1
		case 3:  return new int[] { 86 };      // French Cup
		case 4:  return new int[] { 100 };     // PES League
		case 5:  return new int[] { 102 };     // PES Cup
		case 6:  return new int[] { 80 };      // Eredivisie
		case 7:  return new int[] { 84 };      // Dutch Cup
		case 8:  return new int[] { 79 };      // Serie A
		case 9:  return new int[] { 82 };      // Italian Cup
		case 10: return new int[] { 81 };      // Liga BBVA
		case 11: return new int[] { 83 };      // Spanish Cup
		case 12: return new int[] { 101 };     // Liga Portugal
		case 13: return new int[] { 103 };     // Portuguese Cup
		case 14: return new int[] { 113 };     // Brazilian League
		case 15: return new int[] { 114 };     // Brazilian Cup
		case 16: return new int[] { 111, 99 }; // WE League / D2 League
		case 17: return new int[] { 112 };     // WE Cup / D2 Cup
		case 18: return new int[] { 67 };      // African Cup
		case 19: return new int[] { 68 };      // American Cup
		case 20: return new int[] { 109 };     // Asia-Oceanian Cup
		case 21: return new int[] { 66 };      // European Cup
		case 22: return new int[] { 65 };      // International Cup
		default: return null;
		}
	}

	/** Extra dt06 #1..36 item 1 IDs (e.g. Other European Teams = 324), or null if none. */
	public static int[] dt06Item1Ids(LeagueData.Entry e) {
		return isOtherEuropean(e) ? new int[] { 324 } : null;
	}

	public static boolean supported(LeagueData.Entry e) {
		return tableAIds(e) != null || tableBIds(e) != null || dt06Item1Ids(e) != null;
	}

	/**
	 * Writes {@code newName} (or restores the original text when {@code newName} is empty) into all
	 * {@code dt05_*.img} and {@code dt06.img} text tables.
	 *
	 * <p>Uses Kitserver {@code afs2fs} when attached; otherwise, if {@code allowDirectImg} is true,
	 * writes in-place into the vanilla {@code .img} files using zlib level 9 and saving automatic
	 * backups in {@code editor-img-backups\<imgName>\}.
	 */
	public static Result applyName(File game, LeagueData.Entry e, String newName, boolean allowDirectImg) throws IOException {
		if (game == null || !supported(e)) return new Result(0, 0, false);
		Afs2fs fs = new Afs2fs(game);
		boolean useAfs2fs = fs.available();
		if (!useAfs2fs && !allowDirectImg) return new Result(-1, 0, false);

		int[] idsA = tableAIds(e);
		int[] idsB = tableBIds(e);
		int[] idsDt06Item1 = dt06Item1Ids(e);
		String clean = newName == null ? "" : newName.trim();
		File imgDir = new File(game, "img");
		if (!imgDir.isDirectory()) return new Result(0, 0, useAfs2fs);

		int written = 0, overflow = 0;
		File[] imgs = imgDir.listFiles();
		if (imgs != null) {
			Arrays.sort(imgs);
			for (File imgFile : imgs) {
				String nm = imgFile.getName();
				String low = nm.toLowerCase();
				if (low.startsWith("dt05_") && low.endsWith(".img") && imgFile.isFile()) {
					Afs afs = new Afs(imgFile);
					File bakDir = new File(new File(game, "editor-img-backups"), nm);
					for (int[] t : DT05_TARGETS) {
						int[] ids = t[2] == 0 ? idsA : idsB;
						if (ids == null) continue;
						int r = patchEntry(useAfs2fs ? fs : null, afs, bakDir, nm, t[0], t[1], ids, clean);
						if (r > 0) written++;
						else if (r < 0) overflow++;
					}
				}
			}
		}

		File dt06 = new File(imgDir, "dt06.img");
		if (dt06.isFile() && (idsB != null || idsDt06Item1 != null)) {
			Afs afs = new Afs(dt06);
			File bakDir = new File(new File(game, "editor-img-backups"), "dt06.img");
			int itemIdx = idsB != null ? 0 : 1;
			int[] ids = idsB != null ? idsB : idsDt06Item1;
			for (int entry = DT06_FIRST; entry <= DT06_LAST; entry++) {
				if (entry < afs.count() && afs.size[entry] > 0) {
					int r = patchEntry(useAfs2fs ? fs : null, afs, bakDir, "dt06.img", entry, itemIdx, ids, clean);
					if (r > 0) written++;
					else if (r < 0) overflow++;
				}
			}
		}
		return new Result(written, overflow, useAfs2fs);
	}

	/** Returns 1 if written, 0 if unchanged/skipped, -1 if vanilla in-place slot overflowed. */
	private static int patchEntry(Afs2fs fs, Afs afs, File bakDir, String imgName, int entryIdx, int itemIdx,
			int[] targetIds, String newName) throws IOException {
		if (entryIdx < 0 || entryIdx >= afs.count() || afs.size[entryIdx] <= 0) return 0;

		byte[] curRaw;
		byte[] origRaw = null;
		if (fs != null) {
			File ov = fs.override(imgName, entryIdx);
			if (ov == null || newName.isEmpty()) origRaw = afs.raw(entryIdx);
			curRaw = ov != null ? Files.readAllBytes(ov.toPath()) : origRaw;
		} else {
			curRaw = afs.raw(entryIdx);
			if (newName.isEmpty()) origRaw = readBackupOriginal(bakDir, entryIdx, curRaw);
		}

		byte[] dec = Afs.unpack(curRaw);
		TexContainer c = TexContainer.parse(dec);
		if (c == null || itemIdx < 0 || itemIdx >= c.count()) return 0;

		byte[] origItem = null;
		if (newName.isEmpty() && origRaw != null) {
			TexContainer oc = TexContainer.parse(Afs.unpack(origRaw));
			if (oc != null && itemIdx < oc.count()) origItem = oc.item(itemIdx);
		}

		byte[] patched = patchStringTable(c.item(itemIdx), targetIds, newName, origItem);
		if (patched == null) return 0;

		c.replace(itemIdx, patched);
		if (fs != null) {
			byte[] packed = Afs.repackLike(curRaw, c.data);
			fs.write(imgName, entryIdx, "leaguenames", packed);
			return 1;
		}
		// Vanilla direct write: compress at level 9 and require strict in-place fit (never grow or shift .img)
		byte[] packed = packLikeLevel9(curRaw, c.data);
		if (packed.length > afs.availableInPlace(entryIdx)) return -1;
		afs.writeEntry(entryIdx, packed, bakDir);
		return 1;
	}

	/** Reads the original raw entry bytes from editor-img-backups/<imgName>/<entry>.bin (skipping 8-byte header). */
	private static byte[] readBackupOriginal(File bakDir, int entryIdx, byte[] fallback) throws IOException {
		if (bakDir != null) {
			File bak = new File(bakDir, entryIdx + ".bin");
			if (bak.isFile()) {
				byte[] b = Files.readAllBytes(bak.toPath());
				if (b.length > 8) return Arrays.copyOfRange(b, 8, b.length);
			}
		}
		return fallback;
	}

	/** Repacks WESYS with zlib level 9 for compact in-place .img writes. */
	public static byte[] packLikeLevel9(byte[] like, byte[] data) {
		if (like == null || like.length < 16 || like[3] != 'W' || like[4] != 'E' || like[5] != 'S'
				|| like[6] != 'Y' || like[7] != 'S' || like[2] != 1) {
			return Afs.repackLike(like, data);
		}
		Deflater d = new Deflater(9);
		d.setInput(data);
		d.finish();
		ByteArrayOutputStream bo = new ByteArrayOutputStream(data.length / 2 + 64);
		byte[] buf = new byte[65536];
		while (!d.finished()) bo.write(buf, 0, d.deflate(buf));
		d.end();
		byte[] z = bo.toByteArray();
		byte[] o = new byte[16 + z.length];
		System.arraycopy(like, 0, o, 0, 8);
		Afs.put32(o, 8, z.length);
		Afs.put32(o, 12, data.length);
		System.arraycopy(z, 0, o, 16, z.length);
		return o;
	}

	/**
	 * Patches one PES 2013 text table item.
	 * Format: u32 count, u32 unk, count * {u32 id, u16 bytesWithNull, u16 chars, u32 offset}, UTF-8 strings.
	 * Returns null if no string needed changing.
	 */
	public static byte[] patchStringTable(byte[] tbl, int[] targetIds, String newName, byte[] origTbl) {
		if (tbl == null || tbl.length < 8 || targetIds == null) return null;
		int n = Afs.le32(tbl, 0);
		if (n <= 0 || n > 50000 || 8L + 12L * n > tbl.length) return null;

		byte[] out = Arrays.copyOf(tbl, tbl.length);
		ByteArrayOutputStream extra = new ByteArrayOutputStream();
		boolean changed = false;

		for (int i = 0; i < n; i++) {
			int rec = 8 + 12 * i;
			int sid = Afs.le32(out, rec);
			if (!contains(targetIds, sid)) continue;

			int oldByteLen = Afs.le16(out, rec + 4);
			int oldOff = Afs.le32(out, rec + 8);
			if (oldByteLen <= 0 || oldOff < 0 || oldOff + oldByteLen > out.length) continue;

			String rep = newName;
			if (rep == null || rep.isEmpty()) {
				rep = findString(origTbl, sid);
				if (rep == null) continue;
			}

			String current = readNullUtf8(out, oldOff, oldByteLen);
			if (rep.equals(current)) continue;

			byte[] utf8 = rep.getBytes(StandardCharsets.UTF_8);
			int newByteLen = utf8.length + 1;
			int newCharLen = rep.length();
			if (newByteLen > 0xFFFF || newCharLen > 0xFFFF) continue;

			if (newByteLen <= oldByteLen) {
				System.arraycopy(utf8, 0, out, oldOff, utf8.length);
				Arrays.fill(out, oldOff + utf8.length, oldOff + oldByteLen, (byte) 0);
				put16(out, rec + 4, newByteLen);
				put16(out, rec + 6, newCharLen);
			} else {
				int newOff = tbl.length + extra.size();
				extra.write(utf8, 0, utf8.length);
				extra.write(0);
				put16(out, rec + 4, newByteLen);
				put16(out, rec + 6, newCharLen);
				Afs.put32(out, rec + 8, newOff);
			}
			changed = true;
		}
		if (!changed) return null;
		if (extra.size() == 0) return out;
		byte[] tail = extra.toByteArray();
		byte[] merged = new byte[out.length + tail.length];
		System.arraycopy(out, 0, merged, 0, out.length);
		System.arraycopy(tail, 0, merged, out.length, tail.length);
		return merged;
	}

	public static String findString(byte[] tbl, int targetId) {
		if (tbl == null || tbl.length < 8) return null;
		int n = Afs.le32(tbl, 0);
		if (n <= 0 || n > 50000 || 8L + 12L * n > tbl.length) return null;
		for (int i = 0; i < n; i++) {
			int rec = 8 + 12 * i;
			if (Afs.le32(tbl, rec) == targetId) {
				int bl = Afs.le16(tbl, rec + 4);
				int off = Afs.le32(tbl, rec + 8);
				if (bl > 0 && off >= 0 && off + bl <= tbl.length) return readNullUtf8(tbl, off, bl);
			}
		}
		return null;
	}

	private static String readNullUtf8(byte[] b, int off, int len) {
		int end = off + len;
		while (end > off && b[end - 1] == 0) end--;
		return new String(b, off, end - off, StandardCharsets.UTF_8);
	}

	private static int noKsMode = 0; // 0 = ask, 1 = write direct to dt05/dt06, 2 = EDIT.bin only

	/**
	 * Applies {@code newName} (or restores default when empty) to the game's menu text tables.
	 * Uses Kitserver afs2fs automatically when attached; otherwise prompts once for vanilla in-place
	 * writing into dt05_*.img / dt06.img (with automatic backups in editor-img-backups\).
	 * Returns a status line for the UI, or null if nothing to report.
	 */
	public static String syncWithPrompt(javax.swing.JFrame owner, File game, LeagueData.Entry e, String newName) {
		if (!supported(e)) return null;
		if (game == null) {
			return "  Updated EDIT.bin only (set Game folder so fixed menu names also update in-game).";
		}
		boolean hasKs = new Afs2fs(game).available();
		boolean allowDirect = false;
		if (!hasKs) {
			int mode = noKsMode;
			if (mode == 0) {
				javax.swing.JCheckBox remember = new javax.swing.JCheckBox("Remember my choice for this session", false);
				String html = "<html><body style='width:460px'>"
						+ "<b>Kitserver afs2fs is not attached. Update in-game menu texts directly?</b><br><br>"
						+ "Fixed menu names (like <i>PES League</i>, <i>WE League</i>, and team selection headers) "
						+ "live in <tt>dt05_*.img</tt> and <tt>dt06.img</tt>, not in <tt>EDIT.bin</tt>.<br><br>"
						+ "<b>1. Write directly to dt05/dt06 (No Kitserver):</b> patches in-place keeping the exact "
						+ "file size and saves automatic backups in <tt>editor-img-backups\\</tt>.<br>"
						+ "<b>2. EDIT.bin only:</b> keeps the .img files untouched (fixed menus keep their original name).<br>"
						+ "<b>3. Install Kitserver:</b> recommended if you prefer afs2fs overrides."
						+ "</body></html>";
				Object[] content = { new javax.swing.JLabel(html), remember };
				Object[] opts = { "Write directly to dt05/dt06", "EDIT.bin only", "Install Kitserver..." };
				int r = javax.swing.JOptionPane.showOptionDialog(owner, content, "In-game league name",
						javax.swing.JOptionPane.DEFAULT_OPTION, javax.swing.JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
				if (r == 0) mode = 1;
				else if (r == 2) {
					if (owner instanceof Editor) KitserverDialog.show((Editor) owner);
					return "  Updated EDIT.bin (click Apply again after attaching Kitserver).";
				} else {
					mode = 2;
				}
				if (remember.isSelected()) noKsMode = mode;
			}
			if (mode == 2) {
				return "  Updated EDIT.bin only (fixed menu names in dt05/dt06 were not changed).";
			}
			allowDirect = true;
		}
		try {
			Result res = applyName(game, e, newName, allowDirect);
			if (res.written > 0) {
				String how = res.viaAfs2fs ? "via afs2fs" : "directly in dt05/dt06 (backup in editor-img-backups)";
				String ov = res.skippedOverflow > 0 ? " [" + res.skippedOverflow + " skipped: name too long for in-place slot]" : "";
				return "  Updated " + (e.editIndex >= 0 ? "EDIT.bin and " : "") + res.written
						+ " menu text file(s) " + how + ov + "." + (e.editIndex >= 0 ? " Remember File > Save." : "");
			}
			if (res.skippedOverflow > 0) {
				return "  Name is too long to fit in-place without Kitserver (" + res.skippedOverflow + " entries skipped).";
			}
		} catch (IOException ex) {
			javax.swing.JOptionPane.showMessageDialog(owner,
					"Could not update in-game menu texts (dt05/dt06):\n" + ex.getMessage(),
					"Menu texts", javax.swing.JOptionPane.WARNING_MESSAGE);
		}
		return null;
	}

	private static boolean contains(int[] arr, int v) {
		for (int x : arr) if (x == v) return true;
		return false;
	}

	private static void put16(byte[] b, int off, int v) {
		b[off] = (byte) (v & 0xFF);
		b[off + 1] = (byte) ((v >>> 8) & 0xFF);
	}
}
