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
	public static final String IMG = "dt0c.img";
	public static final int FIRST = 6358, BASES = 256;
	public static final int HOME = 0, AWAY = 1, GK = 2;
	public static final String[] KIND = { "Home", "Away", "Goalkeeper" };

	private final File game;
	private final Afs2fs afs2fs;
	private Afs img;

	public GameKits(File game) {
		this.game = game;
		this.afs2fs = new Afs2fs(game);
	}

	public static int entryOf(int base, int kind) {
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

	/** The base the game uses for a team: the EDIT.bin one, or the database one when the EDIT.bin one has no kit. */
	public int baseOf(Team t) {
		int b = t.getKitTextureBase();
		if (hasKit(b) || b == 0xFFFF || b < 0) return b;
		int d = databaseBase(t.id);
		return hasKit(d) ? d : b;
	}

	public static boolean hasKit(int base) {
		return base >= 0 && base < BASES;
	}

	public boolean canWrite() {
		return afs2fs.available() && afs2fs.writeRoot() != null;
	}

	/** Where the entry is read from: the afs2fs file, or null for the .img. */
	public File override(int base, int kind) {
		return afs2fs.override(IMG, entryOf(base, kind));
	}

	private byte[] raw(int entry) throws IOException {
		File ov = afs2fs.override(IMG, entry);
		if (ov != null) return java.nio.file.Files.readAllBytes(ov.toPath());
		if (img == null) {
			File f = new File(new File(game, "img"), IMG);
			if (!f.isFile()) throw new IOException("No " + IMG + " in " + game + "\\img.");
			img = new Afs(f);
		}
		if (entry >= img.count() || img.size[entry] <= 0) throw new IOException(IMG + " has no entry " + entry + ".");
		return img.raw(entry);
	}

	private TexContainer container(byte[] raw) throws IOException {
		TexContainer c = TexContainer.parse(Afs.unpack(raw));
		if (c == null || c.count() == 0) throw new IOException("The entry is not a kit texture container.");
		return c;
	}

	public BufferedImage image(int base, int kind) throws IOException {
		if (!hasKit(base)) return null;
		TexContainer c = container(raw(entryOf(base, kind)));
		int t = Math.min(textureOf(kind), c.count() - 1);
		return WeImage.decode(c.texture(t));
	}

	/** Same picture as an indexed PNG when the texture is 8-bit (keeps its palette). */
	public BufferedImage exportImage(int base, int kind) throws IOException {
		TexContainer c = container(raw(entryOf(base, kind)));
		byte[] t = c.texture(Math.min(textureOf(kind), c.count() - 1));
		BufferedImage ix = WeImage.indexed(t);
		return ix != null ? ix : WeImage.decode(t);
	}

	/** Replaces one kit (scaled to the texture size, converted to its format) and writes it through afs2fs. */
	public File set(int base, int kind, BufferedImage im) throws IOException {
		if (!hasKit(base)) throw new IOException("This team has no game kit in " + IMG + ".");
		if (!canWrite()) throw new IOException("The game folder has no kitserver/afs2fs to write kits to.");
		int entry = entryOf(base, kind);
		byte[] out = encodeKitEntry(entry, kind, im);
		return afs2fs.write(IMG, entry, "kits", out);
	}

	/** Replaces one kit directly inside img\dt0c.img (with backup in editor-img-backups\dt0c.img\). */
	public File setDirect(int base, int kind, BufferedImage im) throws IOException {
		if (!hasKit(base)) throw new IOException("This team has no game kit in " + IMG + ".");
		int entry = entryOf(base, kind);
		byte[] out = encodeKitEntry(entry, kind, im);
		File imgFile = new File(new File(game, "img"), IMG);
		if (img == null) img = new Afs(imgFile);
		File bak = new File(new File(game, "editor-img-backups"), IMG);
		img.writeEntry(entry, out, bak);
		return imgFile;
	}

	private byte[] encodeKitEntry(int entry, int kind, BufferedImage im) throws IOException {
		byte[] r = raw(entry);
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
		return afs2fs.remove(IMG, entryOf(base, kind));
	}
}
