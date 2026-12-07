package editor;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * The game's own kit textures (dt0c.img). See docs/15.
 * The kit record of EDIT.bin has a u16 "texture base" at byte 2 (0xFFFF = no licensed kit). For base B:
 * entry 6358 + 2B holds the goalkeeper kit (its two textures are the same picture) and entry 6359 + 2B holds
 * the player kits: texture 0 = home, texture 1 = away. Each texture is 1024x512, 8-bit. dt0c.img has 512 such
 * entries, so only bases 0-255 have a kit there. An afs2fs file for the entry wins over the .img.
 * Some teams have a base of 256 or more in the EDIT.bin (37 clubs in the original game): the game then uses the
 * base of the team's record in its own database, dt04.img entry 35 (kit records of 316 bytes from byte 32).
 */
public class GameKits {
	public static final String IMG = "dt0c.img", DLC_IMG = "dt0f.img";
	public static final int FIRST = 6358, BASES = 256, DLC_FIRST = 2741, MAX_BASE = 384;
	public static final int HOME = 0, AWAY = 1, GK = 2;
	public static final String[] KIND = { "Home", "Away", "Goalkeeper" };

	private final File game;
	private final Afs2fs afs2fs;
	private Afs img, dlcImg;
	private File dlcFile;

	public GameKits(File game) {
		this.game = game;
		this.afs2fs = new Afs2fs(game);
		this.dlcFile = SpecialTeams.findDlc60File(game);
	}

	public static String imgOf(int base) {
		return base >= BASES ? DLC_IMG : IMG;
	}

	public static int entryOf(int base, int kind) {
		if (base >= BASES) return DLC_FIRST + 2 * (base - BASES) + (kind == GK ? 0 : 1);
		return FIRST + 2 * base + (kind == GK ? 0 : 1);
	}

	public static int textureOf(int kind) {
		return kind == AWAY ? 1 : 0;
	}

	public static final int DB_ENTRY = 35, DB_START = 32, DB_SIZE = 316;
	private java.util.Map<Integer, Integer> dbBases;

	/** The kit base of a team in the game database (dt04.img entry 35), or -1. */
	public int databaseBase(int teamId) {
		if (dbBases == null) {
			dbBases = new java.util.HashMap<Integer, Integer>();
			try {
				File ov = afs2fs.override("dt04.img", DB_ENTRY);
				byte[] r;
				if (ov != null) r = java.nio.file.Files.readAllBytes(ov.toPath());
				else r = new Afs(new File(new File(game, "img"), "dt04.img")).raw(DB_ENTRY);
				byte[] u = Afs.unpack(r);
				for (int o = DB_START; o + DB_SIZE <= u.length; o += DB_SIZE) {
					int id = Afs.le16(u, o), b = Afs.le16(u, o + 2);
					if (id != 0 && !dbBases.containsKey(id)) dbBases.put(id, b);
				}
			} catch (Exception e) {
				// no database
			}
		}
		Integer b = dbBases.get(teamId);
		return b == null ? -1 : b;
	}

	/** The base the game uses for a team: 0-255 in dt0c.img, 256-383 in DLC 6.0 dt0f.img (or dt04 #35 on 1.00). */
	public int baseOf(Team t) {
		int b = t.getKitTextureBase();
		if (b == 0xFFFF || b < 0) return b;
		if (b < BASES) return b;
		if (b < MAX_BASE && dlcFile != null) return b;
		int d = databaseBase(t.id);
		return d >= 0 && d < BASES ? d : b;
	}

	public static boolean hasKit(int base) {
		return base >= 0 && base < MAX_BASE;
	}

	public boolean hasKitForBase(int base) {
		return base >= 0 && (base < BASES || (base < MAX_BASE && dlcFile != null));
	}

	public boolean canWrite() {
		return afs2fs.available() && afs2fs.writeRoot() != null;
	}

	/** Where the entry is read from: the afs2fs file, or null for the .img. */
	public File override(int base, int kind) {
		return afs2fs.override(imgOf(base), entryOf(base, kind));
	}

	private byte[] raw(String imgName, int entry) throws IOException {
		File ov = afs2fs.override(imgName, entry);
		if (ov != null) return java.nio.file.Files.readAllBytes(ov.toPath());
		Afs a;
		if (DLC_IMG.equals(imgName)) {
			if (dlcImg == null) {
				if (dlcFile == null || !dlcFile.isFile()) throw new IOException("No DLC 6.0 " + DLC_IMG + " found.");
				dlcImg = new Afs(dlcFile);
			}
			a = dlcImg;
		} else {
			if (img == null) {
				File f = new File(new File(game, "img"), IMG);
				if (!f.isFile()) throw new IOException("No " + IMG + " in " + game + "\\img.");
				img = new Afs(f);
			}
			a = img;
		}
		if (entry >= a.count() || a.size[entry] <= 0) throw new IOException(imgName + " has no entry " + entry + ".");
		return a.raw(entry);
	}

	private TexContainer container(byte[] raw) throws IOException {
		TexContainer c = TexContainer.parse(Afs.unpack(raw));
		if (c == null || c.count() == 0) throw new IOException("The entry is not a kit texture container.");
		return c;
	}

	public BufferedImage image(int base, int kind) throws IOException {
		if (!hasKitForBase(base)) return null;
		TexContainer c = container(raw(imgOf(base), entryOf(base, kind)));
		int t = Math.min(textureOf(kind), c.count() - 1);
		return WeImage.decode(c.texture(t));
	}

	/** Same picture as an indexed PNG when the texture is 8-bit (keeps its palette). */
	public BufferedImage exportImage(int base, int kind) throws IOException {
		TexContainer c = container(raw(imgOf(base), entryOf(base, kind)));
		byte[] t = c.texture(Math.min(textureOf(kind), c.count() - 1));
		BufferedImage ix = WeImage.indexed(t);
		return ix != null ? ix : WeImage.decode(t);
	}

	/** Replaces one kit (scaled to the texture size, converted to its format) and writes it through afs2fs. */
	public File set(int base, int kind, BufferedImage im) throws IOException {
		if (!hasKitForBase(base)) throw new IOException("This team has no game kit.");
		if (!canWrite()) throw new IOException("The game folder has no kitserver/afs2fs to write kits to.");
		String imgName = imgOf(base);
		int entry = entryOf(base, kind);
		byte[] out = encodeKitEntry(imgName, entry, kind, im);
		return afs2fs.write(imgName, entry, "kits", out);
	}

	/**
	 * Replaces one kit directly inside dt0c.img or dt0f.img (backup in editor-img-backups). The game finds
	 * entries by adding up their 2048 B sectors, so the entry keeps its sector count and never moves; colours
	 * are reduced when needed to fit.
	 */
	public File setDirect(int base, int kind, BufferedImage im) throws IOException {
		if (!hasKitForBase(base)) throw new IOException("This team has no game kit.");
		String imgName = imgOf(base);
		int entry = entryOf(base, kind);
		File target = imgFile(imgName);
		Afs afs = new Afs(target);
		if (entry >= afs.count() || afs.size[entry] <= 0) throw new IOException(imgName + " has no entry " + entry + ".");
		byte[] r = afs.raw(entry);
		for (int colours : new int[] { 256, 128, 64, 48, 32, 24, 16 }) {
			TexContainer c = container(r);
			for (int k = 0; k < c.count(); k++) {
				boolean replaced = kind == GK || k == textureOf(kind);
				byte[] we = replaced ? WeImage.encodeLike(c.texture(k), im) : c.texture(k);
				if (colours < 256) we = WeImage.reduceColours(we, colours);
				else if (!replaced) continue;
				if (we == null) throw new IOException("The kit does not fit in " + imgName + " #" + entry + ".");
				c.setTexture(k, we);
			}
			byte[] out = Afs.repackLike(r, c.data);
			if (out.length <= r.length) out = java.util.Arrays.copyOf(out, r.length);
			else if ((out.length + 2047) / 2048 != (r.length + 2047) / 2048 || out.length > afs.availableInPlace(entry)) continue;
			afs.writeEntry(entry, out, new File(new File(game, "editor-img-backups"), imgName));
			img = dlcImg = null; // re-read the tables
			return target;
		}
		throw new IOException("The kit does not fit in " + imgName + " #" + entry + ".");
	}

	/** Puts back the entry saved before the first direct write (both home and away share one). */
	public boolean restoreDirect(int base, int kind) throws IOException {
		String imgName = imgOf(base);
		boolean done = new Afs(imgFile(imgName)).restoreEntry(entryOf(base, kind), new File(new File(game, "editor-img-backups"), imgName));
		img = dlcImg = null;
		return done;
	}

	private File imgFile(String imgName) throws IOException {
		File f = DLC_IMG.equals(imgName) ? dlcFile : new File(new File(game, "img"), IMG);
		if (f == null || !f.isFile()) throw new IOException("No " + imgName + " found.");
		return f;
	}

	private byte[] encodeKitEntry(String imgName, int entry, int kind, BufferedImage im) throws IOException {
		byte[] r = raw(imgName, entry);
		TexContainer c = container(r);
		if (kind == GK) {
			for (int k = 0; k < c.count(); k++) c.setTexture(k, WeImage.encodeLike(c.texture(k), im));
		} else {
			int k = textureOf(kind);
			c.setTexture(k, WeImage.encodeLike(c.texture(k), im));
		}
		return Afs.repackLike(r, c.data);
	}

	/** Puts back the game's kit (takes away the editor's afs2fs file, or restores the patch's one). */
	public File restore(int base, int kind) throws IOException {
		return afs2fs.remove(imgOf(base), entryOf(base, kind));
	}
}
