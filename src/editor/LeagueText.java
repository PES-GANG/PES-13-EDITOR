package editor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;

/**
 * Patches and restores fixed competition names in the game's language text tables
 * ({@code dt05_*.img} and {@code dt06.img}) via kitserver {@code afs2fs} (knowledge doc 14).
 *
 * <p>In PES 2013, editing a competition name in {@code EDIT.bin} alone does not change the fixed
 * menu labels such as "PES League" / "Liga PES" or "WE League" / "Liga WE" in team selection.
 * Those strings live in two text table formats inside {@code dt05_<lang>.img} (entries 1, 8, 9,
 * 12, 19, 20) and {@code dt06.img} (entries 1..36, 18 languages x 2).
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

	private LeagueText() {
	}

	/** Table A string IDs for an EDIT.bin competition slot, or null if not mapped. */
	static int[] tableAIds(int editIndex) {
		switch (editIndex) {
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
		default: return null;
		}
	}

	/** Table B string IDs for an EDIT.bin competition slot, or null if not mapped. */
	static int[] tableBIds(int editIndex) {
		switch (editIndex) {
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
		default: return null;
		}
	}

	public static boolean supported(LeagueData.Entry e) {
		return e != null && e.editIndex >= 0 && tableAIds(e.editIndex) != null;
	}

	/**
	 * Writes {@code newName} (or restores the game's original text when {@code newName} is empty)
	 * into all {@code dt05_*.img} and {@code dt06.img} text tables via {@code afs2fs}.
	 * Existing afs2fs overrides are read and updated in place so other renamed leagues are preserved.
	 *
	 * @return number of afs2fs files updated, or -1 if kitserver afs2fs is not available.
	 */
	public static int applyName(File game, LeagueData.Entry e, String newName) throws IOException {
		if (game == null || !supported(e)) return 0;
		Afs2fs fs = new Afs2fs(game);
		if (!fs.available()) return -1;

		int[] idsA = tableAIds(e.editIndex);
		int[] idsB = tableBIds(e.editIndex);
		String clean = newName == null ? "" : newName.trim();
		File imgDir = new File(game, "img");
		if (!imgDir.isDirectory()) return 0;

		int written = 0;
		File[] imgs = imgDir.listFiles();
		if (imgs != null) {
			Arrays.sort(imgs);
			for (File imgFile : imgs) {
				String nm = imgFile.getName();
				String low = nm.toLowerCase();
				if (low.startsWith("dt05_") && low.endsWith(".img") && imgFile.isFile()) {
					Afs afs = new Afs(imgFile);
					for (int[] t : DT05_TARGETS) {
						int[] ids = t[2] == 0 ? idsA : idsB;
						if (patchEntry(fs, afs, nm, t[0], t[1], ids, clean)) written++;
					}
				}
			}
		}

		File dt06 = new File(imgDir, "dt06.img");
		if (dt06.isFile()) {
			Afs afs = new Afs(dt06);
			for (int entry = DT06_FIRST; entry <= DT06_LAST; entry++) {
				if (entry < afs.count() && afs.size[entry] > 0) {
					if (patchEntry(fs, afs, "dt06.img", entry, 0, idsB, clean)) written++;
				}
			}
		}
		return written;
	}

	private static boolean patchEntry(Afs2fs fs, Afs afs, String imgName, int entryIdx, int itemIdx,
			int[] targetIds, String newName) throws IOException {
		if (entryIdx < 0 || entryIdx >= afs.count() || afs.size[entryIdx] <= 0) return false;
		File ov = fs.override(imgName, entryIdx);
		byte[] origRaw = (ov == null || newName.isEmpty()) ? afs.raw(entryIdx) : null;
		byte[] curRaw = ov != null ? Files.readAllBytes(ov.toPath()) : origRaw;

		byte[] dec = Afs.unpack(curRaw);
		TexContainer c = TexContainer.parse(dec);
		if (c == null || itemIdx < 0 || itemIdx >= c.count()) return false;

		byte[] origItem = null;
		if (newName.isEmpty() && origRaw != null) {
			TexContainer oc = TexContainer.parse(Afs.unpack(origRaw));
			if (oc != null && itemIdx < oc.count()) origItem = oc.item(itemIdx);
		}

		byte[] patched = patchStringTable(c.item(itemIdx), targetIds, newName, origItem);
		if (patched == null) return false;

		c.replace(itemIdx, patched);
		byte[] packed = Afs.repackLike(curRaw, c.data);
		fs.write(imgName, entryIdx, "leaguenames", packed);
		return true;
	}

	/**
	 * Patches one PES 2013 text table item.
	 * Format: u32 count, u32 unk, count * {u32 id, u16 bytesWithNull, u16 chars, u32 offset}, UTF-8 strings.
	 * Returns null if no string needed changing.
	 */
	public static byte[] patchStringTable(byte[] tbl, int[] targetIds, String newName, byte[] origTbl) {
		if (tbl == null || tbl.length < 8) return null;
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

	private static boolean contains(int[] arr, int v) {
		for (int x : arr) if (x == v) return true;
		return false;
	}

	private static void put16(byte[] b, int off, int v) {
		b[off] = (byte) (v & 0xFF);
		b[off + 1] = (byte) ((v >>> 8) & 0xFF);
	}
}
