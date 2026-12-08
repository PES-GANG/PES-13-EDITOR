package editor;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * Team emblems (and national flags):
 * <ul>
 *   <li>Patches / DLC: {@code dt0f.img} entry 2739 (when present and named, e.g. via afs2fs).</li>
 *   <li>Original game: {@code dt04.img} entry 77 (emblems and national team flags; entry 76 holds extra nationality flags).</li>
 *   <li>Fallback: {@code dt0c.img} entry 2739 (if a patch provides a named pack there).</li>
 * </ul>
 * The entry is a container whose items are named "emblem_8080_&lt;team id, 4 digits&gt;_r" (or "_f"),
 * "flag_8080_&lt;3 letters&gt;" and "leaf_l/leaf_r_8080_&lt;3 letters&gt;"; each item is a WESYS-compressed WE00 texture
 * (256x256 32-bit or 128x128 256 colours). See docs/11. Changes are written through afs2fs (never into the .img).
 */
public class EmblemPack {
	public static final int ENTRY = 2739;
	private static final String[] SOURCE_IMGS = { "dt0f.img", "dt04.img", "dt0c.img" };
	private static final int[] SOURCE_ENTRIES = { 2739, 77, 2739 };

	public final Afs2fs afs2fs;
	public String img;
	public int entry;
	public File source; // the afs2fs file or the .img the pack was read from
	private byte[] raw;
	public TexContainer pack;

	/** Finds the pack in the game folder (afs2fs files first, then the .img files); throws when there is none. */
	public EmblemPack(File game) throws IOException {
		afs2fs = new Afs2fs(game);
		for (int s = 0; s < SOURCE_IMGS.length; s++) {
			String name = SOURCE_IMGS[s];
			int ent = SOURCE_ENTRIES[s];
			File ov = afs2fs.override(name, ent);
			byte[] r = null;
			File from = null;
			if (ov != null) {
				r = java.nio.file.Files.readAllBytes(ov.toPath());
				from = ov;
			} else {
				// For dt0f.img, check ProgramData\KONAMI\Pro Evolution Soccer 2013\download\dt0f.img (DLC 6.0) before img\dt0f.img
				File f = null;
				if ("dt0f.img".equals(name)) {
					File dlc = new File(UpdaterDialog.dlcDownloadDir(), name);
					if (dlc.isFile()) f = dlc;
				}
				if (f == null) f = new File(new File(game, "img"), name);
				if (!f.isFile()) continue;
				Afs a = new Afs(f);
				if (a.count() <= ent || a.size[ent] <= 0) continue;
				r = a.raw(ent);
				from = f;
			}
			TexContainer c = TexContainer.parse(Afs.unpack(r));
			if (c == null || c.count() == 0 || !hasNames(c)) continue;
			img = name;
			entry = ent;
			source = from;
			raw = r;
			pack = c;
			return;
		}
		throw new IOException("No emblem pack found (dt0f.img entry 2739, dt04.img entry 77, or an afs2fs file for them).");
	}

	private static boolean hasNames(TexContainer c) {
		for (int k = 0; k < c.count(); k++) {
			if (c.name(k).startsWith("emblem_")) return true;
		}
		return false;
	}

	public boolean hasNames() {
		return hasNames(pack);
	}

	public int count(String prefix) {
		int n = 0;
		for (int k = 0; k < pack.count(); k++) {
			if (pack.name(k).startsWith(prefix)) n++;
		}
		return n;
	}

	public static String emblemName(int teamId, String suffix) {
		return String.format("emblem_8080_%04d_%s", teamId, suffix);
	}

	/** Item of a team's emblem ("_f" first: the game ignores an "_r" item when there is an "_f" one), or -1. */
	public int emblemItem(int teamId) {
		int k = pack.find(emblemName(teamId, "f"));
		return k >= 0 ? k : pack.find(emblemName(teamId, "r"));
	}

	/** Teams of the two fictional leagues (PES League and WE League): the game reads their emblems as "_f". */
	public static boolean isUnlicensed(int teamId) {
		return (teamId >= 2240 && teamId <= 2255) || (teamId >= 2344 && teamId <= 2357)
				|| teamId == 2293 || teamId == 2297 || teamId == 2298 || teamId == 2308;
	}

	public int flagItem(String code) {
		return code == null || code.length() != 3 ? -1 : pack.find("flag_8080_" + code.toUpperCase());
	}

	public byte[] texture(int item) {
		return pack.texture(item);
	}

	public BufferedImage image(int item) {
		return item < 0 ? null : WeImage.decode(pack.texture(item));
	}

	/** An emblem item to copy the format from: the most common emblem format in the pack. */
	private int template() {
		java.util.Map<String, Integer> n = new java.util.HashMap<String, Integer>();
		int best = -1, bestN = 0;
		for (int k = 0; k < pack.count(); k++) {
			if (!pack.name(k).startsWith("emblem_")) continue;
			byte[] t = pack.texture(k);
			if (!WeImage.canEncode(t)) continue;
			String key = WeImage.describe(t);
			int c = (n.containsKey(key) ? n.get(key) : 0) + 1;
			n.put(key, c);
			if (c > bestN) {
				bestN = c;
				best = k;
			}
		}
		return best;
	}

	/**
	 * Sets a team's emblem from an image (scaled and converted to the format of its current emblem, or of
	 * the pack's usual emblems for a team that has none) and writes the pack through afs2fs.
	 */
	public File setEmblem(int teamId, BufferedImage im) throws IOException {
		int k = emblemItem(teamId);
		if (k >= 0 && putInSlot(k, im)) return writeOverride(raw);
		putEmblemInPack(teamId, im);
		return save();
	}

	/**
	 * Writes the emblem directly into the .img, inside the space of the team's current emblem: no item or
	 * entry changes size or position (the game does not start when the pack is rebuilt). Colours are reduced
	 * if needed to fit. Teams without an emblem in the pack are refused.
	 */
	public File setEmblemDirect(int teamId, BufferedImage im) throws IOException {
		int k = emblemItem(teamId);
		if (k < 0) throw new IOException("Team " + teamId + " has no emblem in the pack; adding one directly is not safe (use Kitserver).");
		if (!putInSlot(k, im)) throw new IOException("The emblem does not fit in the space of the current one.");
		File imgFile = (source != null && source.isFile() && source.getName().equalsIgnoreCase(img))
				? source : new File(new File(afs2fs.game, "img"), img);
		Afs afs = new Afs(imgFile);
		if (raw.length > afs.availableInPlace(entry)) throw new IOException(img + " #" + entry + " does not fit in place.");
		afs.writeEntry(entry, raw, new File(new File(afs2fs.game, "editor-img-backups"), img));
		source = imgFile;
		return imgFile;
	}

	/** Puts the image in item k without changing the item's size; false when it cannot be made to fit. */
	private boolean putInSlot(int k, BufferedImage im) throws IOException {
		int[] it = pack.items.get(k);
		byte[] item = pack.item(k);
		byte[] we = WeImage.encodeLike(pack.texture(k), im);
		byte[] fitted = null;
		if (Afs.isWesys(item) && item[2] == 1) {
			for (int colours : new int[] { 256, 128, 64, 48, 32, 24, 16, 12, 8 }) {
				byte[] t = colours == 256 ? we : WeImage.reduceColours(we, colours);
				if (t == null) break;
				byte[] z = Afs.packItem(item, t);
				if (z.length <= it[1]) {
					fitted = java.util.Arrays.copyOf(z, it[1]);
					break;
				}
			}
		} else if (we.length == item.length) {
			fitted = we;
		}
		if (fitted == null) return false;
		System.arraycopy(fitted, 0, pack.data, it[0], it[1]);
		if (Afs.isWesys(raw) && raw[2] == 0) { // stored entry: change only these bytes, keep its header and padding
			raw = raw.clone();
			System.arraycopy(fitted, 0, raw, 16 + it[0], it[1]);
		} else {
			raw = Afs.repackLike(raw, pack.data);
		}
		return true;
	}

	private File writeOverride(byte[] out) throws IOException {
		File f = afs2fs.write(img, entry, "emblems", out);
		source = f;
		return f;
	}

	private void putEmblemInPack(int teamId, BufferedImage im) throws IOException {
		int k = emblemItem(teamId);
		if (k >= 0) {
			pack.setTexture(k, WeImage.encodeLike(pack.texture(k), im));
		} else {
			int t = template();
			if (t < 0) throw new IOException("The pack has no emblem to copy the format from.");
			byte[] like = pack.item(t);
			byte[] we = WeImage.encodeLike(pack.texture(t), im);
			pack.add(emblemName(teamId, isUnlicensed(teamId) ? "f" : "r"), Afs.repackLike(like, we));
		}
	}

	public File setTexture(int item, BufferedImage im) throws IOException {
		pack.setTexture(item, WeImage.encodeLike(pack.texture(item), im));
		return save();
	}

	private File save() throws IOException {
		byte[] out = Afs.repackLike(raw, pack.data);
		File f = afs2fs.write(img, entry, "emblems", out);
		raw = out;
		source = f;
		return f;
	}
}
