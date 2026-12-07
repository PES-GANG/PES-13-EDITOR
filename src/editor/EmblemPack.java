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

	/** Item of a team's emblem ("_r" first, then "_f"), or -1. */
	public int emblemItem(int teamId) {
		int k = pack.find(emblemName(teamId, "r"));
		return k >= 0 ? k : pack.find(emblemName(teamId, "f"));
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
		putEmblemInPack(teamId, im);
		return save();
	}

	/**
	 * Same as setEmblem, but writes directly into the source .img (compacting with 4-byte alignment + zlib-9
	 * when needed so dt0f.img never grows past its original size) and also mirrors into dt04.img #77 when
	 * dt0f.img #2739 is active and dt04.img #77 also carries that team's emblem.
	 */
	public File setEmblemDirect(int teamId, BufferedImage im) throws IOException {
		putEmblemInPack(teamId, im);
		File imgFile = (source != null && source.isFile() && source.getName().equalsIgnoreCase(img))
				? source : new File(new File(afs2fs.game, "img"), img);
		Afs afs = new Afs(imgFile);
		long avail = afs.availableInPlace(entry);
		byte[] out = Afs.repackLike(raw, pack.data);
		if (avail > 0 && out.length > avail) {
			pack.compact(false);
			out = Afs.repackLike(raw, pack.data);
		}
		if (avail > 0 && out.length > avail) {
			pack.compact(true);
			out = Afs.repackLike(raw, pack.data);
		}
		File bak = new File(new File(afs2fs.game, "editor-img-backups"), img);
		afs.writeEntry(entry, out, bak);
		raw = out;
		source = imgFile;

		// If active pack is dt0f.img #2739, also mirror into img\dt04.img #77 when that emblem exists there
		if ("dt0f.img".equalsIgnoreCase(img)) {
			File dt04File = new File(new File(afs2fs.game, "img"), "dt04.img");
			if (dt04File.isFile()) {
				try {
					Afs a04 = new Afs(dt04File);
					if (a04.count() > 77 && a04.size[77] > 0) {
						byte[] r04 = a04.raw(77);
						TexContainer c04 = TexContainer.parse(Afs.unpack(r04));
						if (c04 != null) {
							int k04 = c04.find(emblemName(teamId, "r"));
							if (k04 < 0) k04 = c04.find(emblemName(teamId, "f"));
							if (k04 >= 0) {
								c04.setTexture(k04, WeImage.encodeLike(c04.texture(k04), im));
								byte[] out04 = Afs.repackLike(r04, c04.data);
								long av04 = a04.availableInPlace(77);
								if (av04 > 0 && out04.length > av04) {
									c04.compact(true);
									out04 = Afs.repackLike(r04, c04.data);
								}
								File bak04 = new File(new File(afs2fs.game, "editor-img-backups"), "dt04.img");
								a04.writeEntry(77, out04, bak04);
							}
						}
					}
				} catch (Exception ex) {
					// non-fatal mirror fallback
				}
			}
		}
		return imgFile;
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
			pack.add(emblemName(teamId, "r"), Afs.repackLike(like, we));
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
