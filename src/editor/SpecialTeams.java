package editor;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/**
 * The Copa Libertadores teams (and Arsenal), which are not in the EDIT.bin: the game keeps them in dt04.img.
 * Entry 42 = list of team ids (u16), entry 39 = name records of 1460 bytes (20 languages x 72, short name at 1440,
 * team id at 1444 and 1446), both after a 32-byte header. Names are written back through afs2fs. See docs/17.
 */
public class SpecialTeams {
	public static final String IMG = "dt04.img";
	public static final int NAMES = 39, LIST = 42, HEAD = 32, REC = 1460, NAME = 72, LANGS = 20;
	private static final Charset UTF8 = Charset.forName("UTF-8");

	private final File game;
	private final Afs2fs afs2fs;
	private byte[] raw, names;
	public final List<Integer> ids = new ArrayList<Integer>();
	private final List<Integer> offsets = new ArrayList<Integer>();
	private boolean modified;

	public SpecialTeams(File game) throws IOException {
		this.game = game;
		this.afs2fs = new Afs2fs(game);
		File ov = afs2fs.override(IMG, NAMES);
		raw = ov != null ? java.nio.file.Files.readAllBytes(ov.toPath()) : img().raw(NAMES);
		names = Afs.unpack(raw);
		for (int o = HEAD; o + REC <= names.length; o += REC) {
			int id = Afs.le16(names, o + 1444);
			if (id == 0) continue;
			ids.add(id);
			offsets.add(o);
		}
		if (ids.isEmpty()) throw new IOException(IMG + " entry " + NAMES + " has no team names.");
	}

	private Afs img() throws IOException {
		File f = new File(new File(game, "img"), IMG);
		if (!f.isFile()) throw new IOException("No " + IMG + " in " + game + "\\img.");
		return new Afs(f);
	}

	public int count() {
		return ids.size();
	}

	public String name(int i, int lang) {
		int o = offsets.get(i) + lang * NAME;
		int n = 0;
		while (n < NAME && names[o + n] != 0) n++;
		return new String(names, o, n, UTF8);
	}

	public String shortName(int i) {
		int o = offsets.get(i) + 1440;
		int n = 0;
		while (n < 4 && names[o + n] != 0) n++;
		return new String(names, o, n, UTF8);
	}

	private void put(int o, int len, String s) {
		byte[] b = s.getBytes(UTF8);
		int n = Math.min(b.length, len - 1);
		while (n > 0 && n < b.length && (b[n] & 0xC0) == 0x80) n--; // do not cut a UTF-8 character
		for (int k = 0; k < len; k++) names[o + k] = k < n ? b[k] : 0;
	}

	/** Sets the name in every language that uses Latin letters (all but Japanese, Russian and Greek). */
	public void setName(int i, String s) {
		for (int l = 0; l < LANGS; l++) {
			if (l == 5 || l == 12 || l == 13) continue;
			put(offsets.get(i) + l * NAME, NAME, s);
		}
		modified = true;
	}

	public void setShortName(int i, String s) {
		put(offsets.get(i) + 1440, 4, s.toUpperCase());
		modified = true;
	}

	public boolean isModified() {
		return modified;
	}

	public boolean canWrite() {
		return afs2fs.available() && afs2fs.writeRoot() != null;
	}

	public File save() throws IOException {
		if (!canWrite()) throw new IOException("The game folder has no kitserver/afs2fs to write to.");
		File f = afs2fs.write(IMG, NAMES, "libertadores-names", Afs.repackLike(raw, names));
		raw = java.nio.file.Files.readAllBytes(f.toPath());
		modified = false;
		return f;
	}

	public File restore() throws IOException {
		return afs2fs.remove(IMG, NAMES);
	}

	public File override() {
		return afs2fs.override(IMG, NAMES);
	}
}
