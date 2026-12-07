package editor;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Competitions (leagues and cups) in PES 2013:
 * <ul>
 *   <li>Names and settings in {@code EDIT.bin}: 23 active records of 196 bytes starting at offset 5,331,394.</li>
 *   <li>Club league structure in {@code EDIT.bin}: 211 u16 team IDs starting at offset 5,336,492 (slot 0 = header).</li>
 *   <li>Competition logos in {@code dt04.img} entries 45..73 (each is a 1-item {@link TexContainer} with a WE00 texture;
 *       replacements are written through kitserver {@code afs2fs}, never modifying {@code dt04.img}).</li>
 * </ul>
 * See {@code docs/14-ligas-y-logos.md}.
 */
public class LeagueData {
	public static final int COMP_OFFSET = 5331394;
	public static final int COMP_SIZE = 196;
	public static final int COMP_COUNT = 23;
	public static final int COMP_NAME_LEN = 76;

	public static final int STRUCT_OFFSET = 5336492;
	public static final int STRUCT_COUNT = 211; // index 0 = header (1), indices 1..210 = club team IDs

	/** A competition or club group shown in the Leagues tab. */
	public static class Entry {
		public final String defaultName;
		public final int editIndex; // 0..22 in EDIT.bin competitions table, or -1 if game-only
		public final int logoEntry; // entry in dt04.img (45..73), or -1 if none
		public final int structStart; // start index in STRUCT_OFFSET u16 array (1..210), or -1 if not a club league
		public final int structSize; // number of club slots in EDIT.bin structure, or 0

		Entry(String defaultName, int editIndex, int logoEntry, int structStart, int structSize) {
			this.defaultName = defaultName;
			this.editIndex = editIndex;
			this.logoEntry = logoEntry;
			this.structStart = structStart;
			this.structSize = structSize;
		}
	}

	/** All leagues, cups and club groups in menu order. */
	public static final Entry[] ENTRIES = {
		// Domestic club leagues (with EDIT.bin name, dt04 logo, and EDIT.bin team structure)
		new Entry("English League",      0, 45,   1, 20),
		new Entry("Ligue 1",             2, 46,  21, 20),
		new Entry("Serie A",             8, 47,  41, 20),
		new Entry("Eredivisie",          6, 48,  61, 18),
		new Entry("Liga BBVA",          10, 49,  79, 20),
		new Entry("Liga Portugal",      12, 51,  99, 16),
		new Entry("Brazilian League",   14, 52, 115, 20),
		new Entry("PES League",          4, 50, 135, 18),
		new Entry("D2 League",          16, 71, 193, 18),
		new Entry("Other European Teams",-1, -1, 153, 24),
		// Domestic cups
		new Entry("English Cup",         1, 55,  -1,  0),
		new Entry("French Cup",          3, 56,  -1,  0),
		new Entry("Italian Cup",         9, 57,  -1,  0),
		new Entry("Dutch Cup",           7, 58,  -1,  0),
		new Entry("Spanish Cup",        11, 59,  -1,  0),
		new Entry("Portuguese Cup",     13, 61,  -1,  0),
		new Entry("Brazilian Cup",      15, 62,  -1,  0),
		new Entry("PES Cup",             5, 60,  -1,  0),
		new Entry("D2 Cup",             17, 72,  -1,  0),
		// International cups (editable in EDIT.bin)
		new Entry("European Cup",       21, 63,  -1,  0),
		new Entry("African Cup",        18, 64,  -1,  0),
		new Entry("American Cup",       19, 65,  -1,  0),
		new Entry("Asia-Oceanian Cup",  20, 66,  -1,  0),
		new Entry("International Cup",  22, 67,  -1,  0),
		// Game-only international / club competitions (logo in dt04.img)
		new Entry("UEFA Champions League",-1, 53, -1, 0),
		new Entry("Copa Libertadores",  -1, 54,  -1,  0),
		new Entry("UEFA Europa League", -1, 68,  -1,  0),
		new Entry("UEFA Super Cup",     -1, 69,  -1,  0),
		new Entry("Konami Cup / Sudamericana", -1, 70, -1, 0),
		new Entry("Club World Cup",     -1, 73,  -1,  0)
	};

	/** Matches a group header name from the Teams list (default, edited, or continent) to a competition entry. */
	public Entry findByGroupName(String groupName) {
		if (groupName == null) return ENTRIES[0];
		String g = groupName.trim().toLowerCase();
		for (Entry e : ENTRIES) {
			if (e.defaultName.equalsIgnoreCase(g)) return e;
			String ed = getEditedName(e);
			if (!ed.isEmpty() && ed.equalsIgnoreCase(g)) return e;
		}
		if (g.contains("premier") || g.contains("english")) return ENTRIES[0];
		if (g.contains("ligue 1") || g.contains("francia") || g.contains("france")) return ENTRIES[1];
		if (g.contains("serie a") || g.contains("italia")) return ENTRIES[2];
		if (g.contains("eredivisie") || g.contains("holanda")) return ENTRIES[3];
		if (g.contains("bbva") || g.contains("laliga") || g.contains("espa")) return ENTRIES[4];
		if (g.contains("portugal") || g.contains("primera liga")) return ENTRIES[5];
		if (g.contains("brasil") || g.contains("brazil")) return ENTRIES[6];
		if (g.contains("pes league") || g.contains("bundesliga")) return ENTRIES[7];
		if (g.contains("d2") || g.contains("segunda") || g.contains("championship")) return ENTRIES[8];
		if (g.contains("other european") || g.contains("otros europ")) return ENTRIES[9];
		if (g.equals("europe") || g.contains("europa")) return ENTRIES[19]; // European Cup
		if (g.contains("africa") || g.contains("áfrica")) return ENTRIES[20]; // African Cup
		if (g.contains("south america") || g.contains("sudam") || g.contains("north and central")) return ENTRIES[21]; // American Cup
		if (g.contains("asia") || g.contains("ocean")) return ENTRIES[22]; // Asia-Oceanian Cup
		if (g.contains("libertadores") || g.contains("latin american") || g.contains("latinoam")) return ENTRIES[25]; // Copa Libertadores
		if (g.contains("classic") || g.contains("clásic")) return ENTRIES[23]; // International Cup
		return ENTRIES[0];
	}

	private final EditFile file;

	public LeagueData(EditFile file) {
		this.file = file;
	}

	private int compAdr(int editIndex) {
		return COMP_OFFSET + editIndex * COMP_SIZE;
	}

	/** Edited name in EDIT.bin, or empty string when using the game's default name. */
	public String getEditedName(Entry e) {
		if (e.editIndex < 0) return "";
		return file.utf8(compAdr(e.editIndex), COMP_NAME_LEN);
	}

	/** Display name: the edited name if set, otherwise the default name. */
	public String displayName(Entry e) {
		String s = getEditedName(e);
		return s.isEmpty() ? e.defaultName : s;
	}

	/** Sets the competition name (writes both name fields and sets the edited flag). Empty clears it. */
	public void setName(Entry e, String name) {
		if (e.editIndex < 0) return;
		int a = compAdr(e.editIndex);
		String n = name == null ? "" : name.trim();
		file.putUtf8(a, COMP_NAME_LEN, n);
		file.putUtf8(a + COMP_NAME_LEN, COMP_NAME_LEN, n);
		int flags = file.data[a + 191] & 0xFF;
		if (n.isEmpty()) flags &= ~0x01;
		else flags |= 0x01;
		file.data[a + 191] = (byte) flags;
		file.setModified();
	}

	/** Ball ID configured for this competition (byte +189, 0..255). */
	public int getBallId(Entry e) {
		if (e.editIndex < 0) return 0;
		return file.data[compAdr(e.editIndex) + 189] & 0xFF;
	}

	public void setBallId(Entry e, int ballId) {
		if (e.editIndex < 0) return;
		int a = compAdr(e.editIndex);
		int v = Math.max(0, Math.min(255, ballId));
		if ((file.data[a + 189] & 0xFF) == v) return;
		file.data[a + 189] = (byte) v;
		file.data[a + 191] = (byte) ((file.data[a + 191] & 0xFF) | 0x02);
		file.setModified();
	}

	// ---- EDIT.bin league structure (offset 5,336,492) ----

	public int teamIdAt(Entry e, int slot) {
		if (e.structStart < 0 || slot < 0 || slot >= e.structSize) return 0;
		return file.u16(STRUCT_OFFSET + (e.structStart + slot) * 2);
	}

	public void setTeamIdAt(Entry e, int slot, int teamId) {
		if (e.structStart < 0 || slot < 0 || slot >= e.structSize) return;
		file.put16(STRUCT_OFFSET + (e.structStart + slot) * 2, teamId);
		file.setModified();
	}

	/** Swaps two slots, either in the same league or across two leagues. */
	public void swapTeams(Entry a, int slotA, Entry b, int slotB) {
		int idA = teamIdAt(a, slotA);
		int idB = teamIdAt(b, slotB);
		setTeamIdAt(a, slotA, idB);
		setTeamIdAt(b, slotB, idA);
	}

	// ---- Competition logos (dt04.img entries 45..73) ----

	/** Raw bytes of a competition logo entry from afs2fs (if overridden) or dt04.img. */
	private static byte[] loadLogoRaw(File game, int logoEntry, boolean[] overridden) throws IOException {
		if (game == null || logoEntry < 0) return null;
		Afs2fs fs = new Afs2fs(game);
		File ov = fs.override("dt04.img", logoEntry);
		if (ov != null) {
			if (overridden != null && overridden.length > 0) overridden[0] = true;
			return Files.readAllBytes(ov.toPath());
		}
		File img = new File(new File(game, "img"), "dt04.img");
		if (!img.isFile()) return null;
		Afs afs = new Afs(img);
		if (logoEntry >= afs.count() || afs.size[logoEntry] <= 0) return null;
		if (overridden != null && overridden.length > 0) overridden[0] = false;
		return afs.raw(logoEntry);
	}

	public static byte[] loadLogoTexture(File game, int logoEntry, boolean[] overridden) throws IOException {
		byte[] raw = loadLogoRaw(game, logoEntry, overridden);
		if (raw == null) return null;
		byte[] dec = Afs.unpack(raw);
		TexContainer c = TexContainer.parse(dec);
		if (c != null && c.count() > 0) return c.texture(0);
		return dec;
	}

	public static BufferedImage loadLogoImage(File game, int logoEntry, boolean[] overridden) throws IOException {
		byte[] tex = loadLogoTexture(game, logoEntry, overridden);
		return tex == null ? null : WeImage.decode(tex);
	}

	/** Replaces a competition logo in dt04.img via afs2fs (never modifies dt04.img). */
	public static File importLogo(File game, Entry e, BufferedImage im) throws IOException {
		if (game == null || e.logoEntry < 0) throw new IOException("No logo entry for this competition.");
		Afs2fs fs = new Afs2fs(game);
		if (!fs.available()) throw new IOException("Kitserver afs2fs is required to replace competition logos (no kitserver/Server config.txt found).");
		byte[] raw = loadLogoRaw(game, e.logoEntry, null);
		if (raw == null) throw new IOException("Could not read dt04.img entry " + e.logoEntry + ".");
		byte[] dec = Afs.unpack(raw);
		TexContainer c = TexContainer.parse(dec);
		byte[] outDec;
		if (c != null && c.count() > 0) {
			byte[] origTex = c.texture(0);
			c.setTexture(0, WeImage.encodeLike(origTex, im));
			outDec = c.data;
		} else {
			outDec = WeImage.encodeLike(dec, im);
		}
		byte[] packed = Afs.repackLike(raw, outDec);
		String prefix = "Logo" + e.defaultName.replaceAll("[^A-Za-z0-9]", "");
		return fs.write("dt04.img", e.logoEntry, prefix, packed);
	}

	/** Restores a competition logo's afs2fs override (or reverts to the oldest backup). */
	public static File restoreLogo(File game, int logoEntry) throws IOException {
		if (game == null || logoEntry < 0) return null;
		Afs2fs fs = new Afs2fs(game);
		return fs.remove("dt04.img", logoEntry);
	}
}
