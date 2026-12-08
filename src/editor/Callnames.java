package editor;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads PES 2013 player callname catalogs from {@code dt0f.img} entries 3003..3012
 * and their corresponding CRI ADX audio clips from {@code dt00_<lang>.img} (or {@code afs2fs}).
 * See {@code docs/29-callnames-y-relatos-dt0f.md}.
 */
public final class Callnames {
	public static final int FIRST_PLAYER_ENTRY = 3003;

	public static final class Lang {
		public final int index;
		public final String code;
		public final String label;
		public final int dt0fEntry;
		public final String audioImg;

		Lang(int index, String code, String label) {
			this.index = index;
			this.code = code;
			this.label = label;
			this.dt0fEntry = FIRST_PLAYER_ENTRY + index;
			this.audioImg = "dt00_" + code + ".img";
		}

		public String toString() {
			return label + " (" + audioImg + ")";
		}
	}

	/** The 10 PES 2013 commentary languages in exact dt0f.img alphabetical order (3003..3012). */
	public static final Lang[] LANGS = {
		new Lang(0, "b", "Portuguese (Brazil)"),
		new Lang(1, "e", "English"),
		new Lang(2, "f", "French"),
		new Lang(3, "g", "German"),
		new Lang(4, "h", "Greek"),
		new Lang(5, "i", "Italian"),
		new Lang(6, "j", "Japanese"),
		new Lang(7, "m", "Spanish (LatAm)"),
		new Lang(8, "p", "Portuguese"),
		new Lang(9, "s", "Spanish (Spain)")
	};

	public static final class Entry {
		public final int id;
		public final String name;
		public final int[] adx; // non-zero dt00_<lang>.img entry indices

		Entry(int id, String name, int[] adx) {
			this.id = id;
			this.name = name;
			this.adx = adx;
		}

		public String toString() {
			return String.format("%s   (ID %d, %d clip%s)", name, id, adx.length, adx.length == 1 ? "" : "s");
		}
	}

	public static final class Catalog {
		public final Lang lang;
		public final List<Entry> entries;
		public final Map<Integer, Entry> byId;

		Catalog(Lang lang, List<Entry> entries) {
			this.lang = lang;
			this.entries = entries;
			this.byId = new HashMap<Integer, Entry>(entries.size() * 2);
			for (Entry e : entries) byId.put(e.id, e);
		}
	}

	private static final Map<String, Catalog> catalogCache = new HashMap<String, Catalog>();
	private static final Map<String, Afs> afsCache = new HashMap<String, Afs>();

	private Callnames() {
	}

	/** Languages whose dt00_<lang>.img is present in game\img\ (or all 10 if none found). */
	public static List<Lang> installedLangs(File game) {
		List<Lang> out = new ArrayList<Lang>();
		if (game != null) {
			File imgDir = new File(game, "img");
			for (Lang l : LANGS) {
				if (new File(imgDir, l.audioImg).isFile()) out.add(l);
			}
		}
		if (out.isEmpty()) {
			for (Lang l : LANGS) out.add(l);
		}
		return out;
	}

	/** Picks Spanish (Spain), Spanish (LatAm), or English as preferred default when installed. */
	public static Lang preferredLang(List<Lang> langs) {
		String[] pref = { "s", "m", "e" };
		for (String c : pref) {
			for (Lang l : langs) if (l.code.equals(c)) return l;
		}
		return langs.isEmpty() ? LANGS[1] : langs.get(0);
	}

	public static File findDt0f(File game) {
		if (game == null) return null;
		File dlc = new File(UpdaterDialog.dlcDownloadDir(), "dt0f.img");
		if (dlc.isFile()) return dlc;
		File local = new File(new File(game, "img"), "dt0f.img");
		return local.isFile() ? local : null;
	}

	/** Loads and caches the player callname catalog for one language from dt0f.img. */
	public static synchronized Catalog load(File game, Afs2fs afs2fs, Lang lang) throws IOException {
		if (game == null || lang == null) return null;
		File ov = afs2fs != null ? afs2fs.override("dt0f.img", lang.dt0fEntry) : null;
		File src = ov != null ? ov : findDt0f(game);
		if (src == null || !src.isFile()) {
			throw new IOException("dt0f.img not found in game folder or DLC folder.");
		}
		String key = src.getAbsolutePath() + "|" + src.lastModified() + "|" + lang.dt0fEntry;
		Catalog cached = catalogCache.get(key);
		if (cached != null) return cached;

		byte[] raw;
		if (ov != null) {
			raw = Files.readAllBytes(ov.toPath());
		} else {
			Afs afs = cachedAfs(src);
			if (lang.dt0fEntry >= afs.count() || afs.size[lang.dt0fEntry] <= 0) {
				throw new IOException("dt0f.img does not contain entry #" + lang.dt0fEntry + ".");
			}
			raw = afs.raw(lang.dt0fEntry);
		}
		TexContainer c = TexContainer.parse(Afs.unpack(raw));
		if (c == null || c.count() < 2) throw new IOException("dt0f.img #" + lang.dt0fEntry + " is not a callname table.");
		byte[] b = c.item(1);
		int count = Afs.le32(b, 0);
		if (count <= 0 || 4L + 88L * count > b.length) {
			throw new IOException("Invalid callname table in dt0f.img #" + lang.dt0fEntry + ".");
		}
		List<Entry> list = new ArrayList<Entry>(count);
		for (int i = 0; i < count; i++) {
			int a = 4 + i * 88;
			int id = Afs.le32(b, a);
			int nAdx = 0;
			int[] tmp = new int[6];
			for (int j = 0; j < 6; j++) {
				int v = Afs.le32(b, a + 4 + j * 4);
				if (v > 0) tmp[nAdx++] = v;
			}
			int[] adx = new int[nAdx];
			System.arraycopy(tmp, 0, adx, 0, nAdx);
			int end = a + 28;
			while (end < a + 88 && b[end] != 0) end++;
			String nm = new String(b, a + 28, end - (a + 28), StandardCharsets.UTF_8).trim();
			list.add(new Entry(id, nm, adx));
		}
		Catalog cat = new Catalog(lang, list);
		catalogCache.put(key, cat);
		return cat;
	}

	/** Reads a raw CRI ADX clip from afs2fs override or dt00_<lang>.img. */
	public static byte[] readClip(File game, Afs2fs afs2fs, Lang lang, int adxEntry) throws IOException {
		if (game == null || lang == null || adxEntry <= 0) return null;
		if (afs2fs != null) {
			File ov = afs2fs.override(lang.audioImg, adxEntry);
			if (ov != null && ov.isFile()) return Files.readAllBytes(ov.toPath());
		}
		File imgFile = new File(new File(game, "img"), lang.audioImg);
		if (!imgFile.isFile()) {
			throw new IOException(lang.audioImg + " not found in " + new File(game, "img").getPath());
		}
		Afs afs = cachedAfs(imgFile);
		if (adxEntry >= afs.count() || afs.size[adxEntry] <= 0) {
			throw new IOException("Entry #" + adxEntry + " not found in " + lang.audioImg);
		}
		return afs.raw(adxEntry);
	}

	private static synchronized Afs cachedAfs(File imgFile) throws IOException {
		String key = imgFile.getAbsolutePath() + "|" + imgFile.lastModified() + "|" + imgFile.length();
		Afs a = afsCache.get(key);
		if (a == null) {
			a = new Afs(imgFile);
			afsCache.put(key, a);
		}
		return a;
	}
}
