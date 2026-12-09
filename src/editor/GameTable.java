package editor;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * The game's team selection table (knowledge docs 12 and 32): a container of 23 lists of u16 team ids.
 * It is in dt04.img #34 and, with the add-on data, again in dt0f.img #1982, which is the one the game shows.
 * Lists may have any size (checked in game with 30 and 16). Changes go through afs2fs; the .img is not touched.
 */
public class GameTable {
	public static final int DLC_ENTRY = 1982;

	/** One of the two places the table lives in. */
	private static class Place {
		final String img;
		final int entry;

		Place(String img, int entry) {
			this.img = img;
			this.entry = entry;
		}
	}

	/** Existing places, the one the game uses first. */
	private static final Place[] PLACES = { new Place("dt0f.img", DLC_ENTRY), new Place("dt04.img", Leagues.GAME_TABLE_ENTRY) };

	private static boolean isTable(byte[] raw) {
		try {
			TexContainer c = TexContainer.parse(Afs.unpack(raw));
			return c != null && c.count() == Leagues.GAME_GROUPS.length;
		} catch (IOException e) {
			return false;
		}
	}

	/** The entry's bytes: the afs2fs file unless the original is asked for; null when this game does not have it. */
	private static byte[] raw(File game, Place p, boolean original) throws IOException {
		File img = new File(new File(game, "img"), p.img);
		byte[] inImg = null;
		if (img.isFile()) {
			Afs afs = new Afs(img);
			try {
				inImg = afs.raw(p.entry);
			} catch (RuntimeException e) {
				inImg = null; // no such entry
			}
		}
		if (inImg == null || !isTable(inImg)) return null;
		File ov = original ? null : new Afs2fs(game).override(p.img, p.entry);
		if (ov != null) {
			byte[] b = Files.readAllBytes(ov.toPath());
			if (isTable(b)) return b;
		}
		return inImg;
	}

	/** The 23 groups as the game shows them (or as shipped, with original), without empty places. */
	public static List<List<Integer>> read(File game, boolean original) throws IOException {
		for (Place p : PLACES) {
			byte[] b = raw(game, p, original);
			if (b == null) continue;
			TexContainer c = TexContainer.parse(Afs.unpack(b));
			List<List<Integer>> groups = new ArrayList<List<Integer>>();
			for (int k = 0; k < c.count(); k++) {
				byte[] it = c.item(k);
				List<Integer> ids = new ArrayList<Integer>();
				for (int i = 0; i + 1 < it.length; i += 2) {
					int id = Afs.le16(it, i);
					if (id != 0) ids.add(id);
				}
				groups.add(ids);
			}
			return groups;
		}
		throw new IOException("The team selection table was not found in this game folder.");
	}

	/** Rebuilds the container with new lists: same header, items one after the other on 16-byte boundaries. */
	static byte[] build(byte[] container, List<List<Integer>> groups) {
		int first = Afs.le32(container, 8);
		int size = first;
		for (List<Integer> g : groups) size += ((g.size() + (g.size() & 1)) * 2 + 15) & ~15;
		byte[] out = new byte[size];
		System.arraycopy(container, 0, out, 0, first);
		int at = first;
		for (int k = 0; k < groups.size(); k++) {
			List<Integer> g = groups.get(k);
			int bytes = (g.size() + (g.size() & 1)) * 2; // even number of places, as in the original
			Afs.put32(out, 8 + 12 * k, at);
			Afs.put32(out, 12 + 12 * k, bytes);
			for (int i = 0; i < g.size(); i++) {
				out[at + 2 * i] = (byte) (int) g.get(i);
				out[at + 2 * i + 1] = (byte) (g.get(i) >> 8);
			}
			at += (bytes + 15) & ~15;
		}
		return out;
	}

	/** Writes the groups into every copy of the table this game has; returns the files written. */
	public static List<File> write(File game, List<List<Integer>> groups) throws IOException {
		if (Leagues.fromPatch(game) != null) {
			throw new IOException("This patch takes its team selection from Server\\Files\\leagues, not from the game table.");
		}
		Afs2fs fs = new Afs2fs(game);
		if (!fs.available()) throw new IOException("Kitserver afs2fs is required (Tools > Kitserver).");
		if (groups.size() != Leagues.GAME_GROUPS.length) throw new IOException("The table must keep its 23 groups.");
		List<File> written = new ArrayList<File>();
		for (Place p : PLACES) {
			byte[] b = raw(game, p, false);
			if (b == null) continue;
			byte[] built = build(Afs.unpack(b), groups);
			written.add(fs.write(p.img, p.entry, "leaguetable", Afs.repackLike(b, built)));
		}
		if (written.isEmpty()) throw new IOException("The team selection table was not found in this game folder.");
		return written;
	}
}
