package editor;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads and writes PES 2013 player callname catalogs from {@code dt0f.img} entries 3003..3012
 * and their corresponding CRI ADX audio clips in {@code dt00_<lang>.img} (via {@code afs2fs}).
 *
 * <p>Each 88-byte player callname record has 6 ADX slots:
 * <ul>
 *   <li>Slot 0 (+4): Pass / normal callname</li>
 *   <li>Slot 3 (+16): Shot attempt / excited callname</li>
 * </ul>
 * See {@code docs/29-callnames-y-relatos-dt0f.md}.
 */
public final class Callnames {
	public static final int FIRST_PLAYER_ENTRY = 3003;
	public static final int FIRST_EVENT_ENTRY = 3013;
	public static final int FIRST_TEAM_ENTRY = 3023;

	public static final class Lang {
		public final int index;
		public final String code;
		public final String label;
		public final int dt0fEntry;
		public final int dt0fEventEntry;
		public final int dt0fTeamEntry;
		public final String audioImg;

		Lang(int index, String code, String label) {
			this.index = index;
			this.code = code;
			this.label = label;
			this.dt0fEntry = FIRST_PLAYER_ENTRY + index;
			this.dt0fEventEntry = FIRST_EVENT_ENTRY + index;
			this.dt0fTeamEntry = FIRST_TEAM_ENTRY + index;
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
		public final int[] slots; // length 6: slots[0] = Pass, slots[3] = Shot attempt

		public Entry(int id, String name, int[] slots) {
			this.id = id;
			this.name = name;
			this.slots = Arrays.copyOf(slots, 6);
		}

		public int passAdx() {
			return slots[0];
		}

		public int shotAdx() {
			return slots[3];
		}

		public int firstAdx() {
			for (int v : slots) if (v > 0) return v;
			return 0;
		}

		public String toString() {
			StringBuilder sb = new StringBuilder();
			if (slots[0] > 0) sb.append("Pass");
			if (slots[3] > 0) {
				if (sb.length() > 0) sb.append(" + ");
				sb.append("Shot");
			}
			for (int i = 0; i < 6; i++) {
				if (i != 0 && i != 3 && slots[i] > 0) {
					if (sb.length() > 0) sb.append(" + ");
					sb.append("#").append(i + 1);
				}
			}
			return String.format("%s   (ID %d%s)", name, id, sb.length() > 0 ? " — " + sb : "");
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

	private static byte[] readDt0fEntry(File game, Afs2fs afs2fs, int entry) throws IOException {
		File ov = afs2fs != null ? afs2fs.override("dt0f.img", entry) : null;
		if (ov != null && ov.isFile()) return Files.readAllBytes(ov.toPath());
		File src = findDt0f(game);
		if (src == null || !src.isFile()) throw new IOException("dt0f.img not found in game folder or DLC folder.");
		Afs afs = cachedAfs(src);
		if (entry >= afs.count() || afs.size[entry] <= 0) {
			throw new IOException("dt0f.img does not contain entry #" + entry + ".");
		}
		return afs.raw(entry);
	}

	/** Loads and caches the player callname catalog for one language from dt0f.img. */
	public static synchronized Catalog load(File game, Afs2fs afs2fs, Lang lang) throws IOException {
		if (game == null || lang == null) return null;
		File ov = afs2fs != null ? afs2fs.override("dt0f.img", lang.dt0fEntry) : null;
		File src = ov != null ? ov : findDt0f(game);
		if (src == null || !src.isFile()) {
			throw new IOException("dt0f.img not found in game folder or DLC folder.");
		}
		String key = src.getAbsolutePath() + "|" + src.lastModified() + "|" + src.length() + "|" + lang.dt0fEntry;
		Catalog cached = catalogCache.get(key);
		if (cached != null) return cached;

		byte[] raw = readDt0fEntry(game, afs2fs, lang.dt0fEntry);
		List<Entry> list = parseItem1(raw, lang.dt0fEntry);
		Catalog cat = new Catalog(lang, list);
		catalogCache.put(key, cat);
		return cat;
	}

	public static List<Entry> parseItem1(byte[] rawEntry, int entryNum) throws IOException {
		TexContainer c = TexContainer.parse(Afs.unpack(rawEntry));
		if (c == null || c.count() < 2) throw new IOException("dt0f.img #" + entryNum + " is not a callname table.");
		byte[] b = c.item(1);
		int count = Afs.le32(b, 0);
		if (count <= 0 || 4L + 88L * count > b.length) {
			throw new IOException("Invalid callname table in dt0f.img #" + entryNum + ".");
		}
		List<Entry> list = new ArrayList<Entry>(count);
		for (int i = 0; i < count; i++) {
			int a = 4 + i * 88;
			int id = Afs.le32(b, a);
			int[] slots = new int[6];
			for (int j = 0; j < 6; j++) slots[j] = Afs.le32(b, a + 4 + j * 4);
			int end = a + 28;
			while (end < a + 88 && b[end] != 0) end++;
			String nm = new String(b, a + 28, end - (a + 28), StandardCharsets.UTF_8).trim();
			list.add(new Entry(id, nm, slots));
		}
		return list;
	}

	/**
	 * Adds or updates a custom player callname (Pass = slot 0, Shot attempt = slot 3) in the selected
	 * commentary language via Kitserver afs2fs (writes .adx files into dt00_<lang>.img and updates
	 * dt0f.img #<3003+lang>).
	 *
	 * @return the saved Entry with its allocated ADX slot numbers.
	 */
	public static synchronized Entry saveCustomCallname(File game, Afs2fs afs2fs, Lang lang, int callnameId,
			String displayName, byte[] passAdx, byte[] shotAdx) throws IOException {
		if (game == null || lang == null) throw new IOException("Game folder is not set.");
		if (afs2fs == null || !afs2fs.available()) {
			throw new IOException("Kitserver afs2fs is required to add custom callnames (attach Kitserver in Tools > Kitserver).");
		}
		if (callnameId <= 0) throw new IOException("Callname ID must be greater than 0.");
		if (passAdx == null && shotAdx == null) throw new IOException("Choose at least one audio file (Pass or Shot attempt).");

		String name = displayName == null ? "" : displayName.trim();
		if (name.isEmpty()) name = "ID " + callnameId;

		byte[] raw = readDt0fEntry(game, afs2fs, lang.dt0fEntry);
		TexContainer container = TexContainer.parse(Afs.unpack(raw));
		if (container == null || container.count() < 3) {
			throw new IOException("dt0f.img #" + lang.dt0fEntry + " is not a valid 3-item callname container.");
		}
		List<Entry> entries = parseItem1(raw, lang.dt0fEntry);

		Entry existing = null;
		int existingIdx = -1;
		for (int i = 0; i < entries.size(); i++) {
			if (entries.get(i).id == callnameId) {
				existing = entries.get(i);
				existingIdx = i;
				break;
			}
		}

		int[] slots = existing != null ? Arrays.copyOf(existing.slots, 6) : new int[6];
		List<Integer> freeSlots = null;
		int freePtr = 0;

		if (passAdx != null) {
			if (slots[0] <= 0) {
				if (freeSlots == null) freeSlots = findFreeAdxSlots(game, afs2fs, lang, entries);
				if (freePtr >= freeSlots.size()) throw new IOException("No free ADX slots left in " + lang.audioImg + ".");
				slots[0] = freeSlots.get(freePtr++);
			}
			afs2fs.write(lang.audioImg, slots[0], "callname", ".adx", passAdx);
		}
		if (shotAdx != null) {
			if (slots[3] <= 0) {
				if (freeSlots == null) freeSlots = findFreeAdxSlots(game, afs2fs, lang, entries);
				if (freePtr >= freeSlots.size()) throw new IOException("No free ADX slots left in " + lang.audioImg + ".");
				slots[3] = freeSlots.get(freePtr++);
			}
			afs2fs.write(lang.audioImg, slots[3], "callname", ".adx", shotAdx);
		}

		Entry updated = new Entry(callnameId, name, slots);
		if (existingIdx >= 0) {
			entries.set(existingIdx, updated);
		} else {
			insertAlphabetically(entries, updated);
		}

		byte[][] rebuilt = buildItems(entries);
		container.replace(0, rebuilt[0]);
		container.replace(1, rebuilt[1]);
		container.replace(2, rebuilt[2]);

		byte[] packed = Afs.repackLike(raw, container.data);
		afs2fs.write("dt0f.img", lang.dt0fEntry, "callnames", packed);
		catalogCache.clear();
		return updated;
	}

	/** Inserts a new callname into the A..Z sorted list (keeping trailing "dummy data" entries at the end). */
	private static void insertAlphabetically(List<Entry> entries, Entry item) {
		int bucket = alphaBucket(item.name);
		String key = sortKey(item.name);
		int pos = entries.size();
		for (int i = 0; i < entries.size(); i++) {
			Entry cur = entries.get(i);
			int cb = alphaBucket(cur.name);
			if (cb > bucket || (cb == bucket && sortKey(cur.name).compareTo(key) > 0)) {
				pos = i;
				break;
			}
		}
		entries.add(pos, item);
	}

	private static int alphaBucket(String name) {
		if (name == null || name.isEmpty() || name.equalsIgnoreCase("dummy data")) return 26;
		String n = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
		if (n.isEmpty()) return 26;
		char ch = Character.toUpperCase(n.charAt(0));
		return (ch >= 'A' && ch <= 'Z') ? (ch - 'A') : 26;
	}

	private static String sortKey(String name) {
		if (name == null) return "";
		return Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase();
	}

	/**
	 * Rebuilds the 3 items of a dt0f.img player callname container:
	 * item 0 (sorted {callnameId, index}), item 1 (88-byte records), item 2 (28 * u32 A..Z offsets).
	 */
	public static byte[][] buildItems(List<Entry> entries) {
		int n = entries.size();

		// Item 1: 4 + n * 88
		byte[] item1 = new byte[4 + n * 88];
		Afs.put32(item1, 0, n);
		for (int i = 0; i < n; i++) {
			Entry e = entries.get(i);
			int a = 4 + i * 88;
			Afs.put32(item1, a, e.id);
			for (int j = 0; j < 6; j++) Afs.put32(item1, a + 4 + j * 4, e.slots[j]);
			byte[] utf = e.name.getBytes(StandardCharsets.UTF_8);
			int len = Math.min(utf.length, 59);
			System.arraycopy(utf, 0, item1, a + 28, len);
		}

		// Item 0: 4 + n * 8, sorted by callname_id ascending for binary search
		List<int[]> pairs = new ArrayList<int[]>(n);
		for (int i = 0; i < n; i++) pairs.add(new int[] { entries.get(i).id, i });
		Collections.sort(pairs, new Comparator<int[]>() {
			public int compare(int[] a, int[] b) {
				return Integer.compare(a[0], b[0]);
			}
		});
		byte[] item0 = new byte[4 + n * 8];
		Afs.put32(item0, 0, n);
		for (int i = 0; i < n; i++) {
			Afs.put32(item0, 4 + i * 8, pairs.get(i)[0]);
			Afs.put32(item0, 8 + i * 8, pairs.get(i)[1]);
		}

		// Item 2: 28 * u32 (0..25 = A..Z first index, 26 = Other/dummy, 27 = 0xFFFFFFFF)
		int[] alpha = new int[28];
		Arrays.fill(alpha, -1);
		for (int i = 0; i < n; i++) {
			int b = alphaBucket(entries.get(i).name);
			if (alpha[b] < 0) alpha[b] = i;
		}
		int last = n;
		for (int b = 26; b >= 0; b--) {
			if (alpha[b] < 0) alpha[b] = last;
			else last = alpha[b];
		}
		alpha[27] = -1;
		byte[] item2 = new byte[112];
		for (int b = 0; b < 28; b++) Afs.put32(item2, b * 4, alpha[b]);

		return new byte[][] { item0, item1, item2 };
	}

	/** Finds unused ADX entry numbers inside dt00_<lang>.img's player callname range. */
	private static List<Integer> findFreeAdxSlots(File game, Afs2fs afs2fs, Lang lang, List<Entry> entries) throws IOException {
		Set<Integer> used = new HashSet<Integer>();
		int minAdx = Integer.MAX_VALUE, maxAdx = 0;
		for (Entry e : entries) {
			for (int v : e.slots) {
				if (v > 0) {
					used.add(v);
					if (v < minAdx) minAdx = v;
					if (v > maxAdx) maxAdx = v;
				}
			}
		}
		// Exclude team callname ADX IDs (#3023 + lang)
		try {
			TexContainer tc = TexContainer.parse(Afs.unpack(readDt0fEntry(game, afs2fs, lang.dt0fTeamEntry)));
			if (tc != null && tc.count() > 0) {
				byte[] tb = tc.item(0);
				int tn = Afs.le32(tb, 0);
				for (int i = 0; i < tn && 4 + (i + 1) * 60 <= tb.length; i++) {
					for (int j = 1; j < 15; j++) {
						int v = Afs.le32(tb, 4 + i * 60 + j * 4);
						if (v > 0) used.add(v);
					}
				}
			}
		} catch (IOException ignored) {
			// continue
		}
		// Exclude any u32 referenced in commentary events (#3013 + lang)
		try {
			byte[] ev = Afs.unpack(readDt0fEntry(game, afs2fs, lang.dt0fEventEntry));
			for (int o = 0; o + 4 <= ev.length; o += 4) {
				int v = Afs.le32(ev, o);
				if (v >= minAdx && v <= maxAdx) used.add(v);
			}
		} catch (IOException ignored) {
			// continue
		}
		List<Integer> free = new ArrayList<Integer>();
		if (minAdx < maxAdx) {
			for (int s = minAdx; s <= maxAdx; s++) {
				if (!used.contains(s)) free.add(s);
			}
		}
		return free;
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
