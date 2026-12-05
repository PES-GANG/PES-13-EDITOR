package editor;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A PES 2013 PC EDIT.bin, kept decrypted in memory. See docs/02 and docs/03.
 */
public class EditFile {
	public static final int EDIT_LENGTH = 7906768;

	public static final int PLAYERS = 808, PLAYER_SIZE = 228, PLAYER_COUNT = 12000;
	public static final int TEAM_NAMES = 2736808, TEAM_NAMES_SIZE = 1460, TEAM_NAMES_COUNT = 610;
	public static final int SQUADS = 3685968, SQUAD_SIZE = 164;
	public static final int KITS = 3764688, KIT_SIZE = 316;
	public static final int TACTICS = 3916368, TACTICS_SIZE = 2756;
	public static final int TEAM_COUNT = 480;
	public static final int SQUAD_MAX = 32;
	public static final int LANGS = 20, NAME_LEN = 72;

	public byte[] data;
	public File file;
	public boolean wasEncrypted;
	private boolean modified;
	private boolean backedUp;

	public final List<Player> players = new ArrayList<Player>();
	public final Map<Integer, Player> playerById = new HashMap<Integer, Player>();
	public final List<Team> teams = new ArrayList<Team>();
	public final Map<Integer, Team> teamById = new HashMap<Integer, Team>();

	public static EditFile load(File f) throws IOException {
		byte[] b = Files.readAllBytes(f.toPath());
		if (!Pes13Crypt.hasMagic(b)) {
			throw new IOException("Not a PES 2013 save file (the first bytes are not 00 00 73 F5).");
		}
		EditFile e = new EditFile();
		e.file = f;
		if (Pes13Crypt.isPlain(b)) {
			e.wasEncrypted = false;
		} else {
			Pes13Crypt.decrypt(b);
			e.wasEncrypted = true;
			if (!Pes13Crypt.isPlain(b)) {
				throw new IOException("The checksums do not match after decrypting: the file is damaged or not a PES 2013 PC save.");
			}
		}
		if (b.length != EDIT_LENGTH) {
			throw new IOException("This is a PES 2013 save file, but not an EDIT.bin (size " + b.length
					+ ", expected " + EDIT_LENGTH + "). Open the EDIT.bin file.");
		}
		e.data = b;
		e.index();
		return e;
	}

	/** Rebuilds the player and team lists from the data. */
	public void index() {
		players.clear();
		playerById.clear();
		for (int i = 0; i < PLAYER_COUNT; i++) {
			int adr = PLAYERS + i * PLAYER_SIZE;
			int id = s32(adr);
			if (id != 0) {
				Player p = new Player(this, i);
				players.add(p);
				playerById.put(id, p);
			}
		}
		teams.clear();
		teamById.clear();
		Map<Integer, Integer> nameRec = new HashMap<Integer, Integer>();
		for (int i = 0; i < TEAM_NAMES_COUNT; i++) {
			int adr = TEAM_NAMES + i * TEAM_NAMES_SIZE;
			int id = u16(adr + 1444);
			if (id > 0 && !nameRec.containsKey(id)) nameRec.put(id, adr);
		}
		for (int i = 0; i < TEAM_COUNT; i++) {
			int adr = SQUADS + i * SQUAD_SIZE;
			int id = s32(adr);
			if (id <= 0 || teamById.containsKey(id)) continue;
			Integer na = nameRec.get(id);
			Team t = new Team(this, id, adr, na == null ? -1 : na, findById(KITS, KIT_SIZE, id, true),
					findById(TACTICS, TACTICS_SIZE, id, true));
			teams.add(t);
			teamById.put(id, t);
		}
		Collections.sort(teams, new Comparator<Team>() {
			public int compare(Team a, Team b) {
				return a.id - b.id;
			}
		});
	}

	private int findById(int base, int size, int id, boolean u16) {
		for (int i = 0; i < TEAM_COUNT; i++) {
			int adr = base + i * size;
			int v = u16 ? u16(adr) : s32(adr);
			if (v == id) return adr;
		}
		return -1;
	}

	public void setModified() {
		modified = true;
	}

	public boolean isModified() {
		return modified;
	}

	/** Saves to the same or another file; encrypts like the original unless told otherwise. */
	public void save(File dest, boolean encrypt) throws IOException {
		if (dest.exists() && !backedUp) {
			String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
			File bak = new File(dest.getPath() + ".bak-" + stamp);
			Files.copy(dest.toPath(), bak.toPath());
			backedUp = true;
		}
		byte[] out = encrypt ? Pes13Crypt.encrypt(data) : refreshPlain();
		FileOutputStream fo = new FileOutputStream(dest);
		try {
			fo.write(out);
		} finally {
			fo.close();
		}
		file = dest;
		modified = false;
	}

	private byte[] refreshPlain() {
		Pes13Crypt.encrypt(data); // refreshes the checksums inside data
		return data.clone();
	}

	// ---- raw access ----
	public int u8(int a) {
		return data[a] & 0xFF;
	}

	public int u16(int a) {
		return (data[a] & 0xFF) | ((data[a + 1] & 0xFF) << 8);
	}

	public int s32(int a) {
		return (data[a] & 0xFF) | ((data[a + 1] & 0xFF) << 8) | ((data[a + 2] & 0xFF) << 16)
				| ((data[a + 3] & 0xFF) << 24);
	}

	public void put8(int a, int v) {
		data[a] = (byte) v;
	}

	public void put16(int a, int v) {
		data[a] = (byte) v;
		data[a + 1] = (byte) (v >> 8);
	}

	public void put32(int a, int v) {
		for (int i = 0; i < 4; i++) data[a + i] = (byte) (v >> (8 * i));
	}

	public String utf8(int a, int len) {
		int n = 0;
		while (n < len && data[a + n] != 0) n++;
		return new String(data, a, n, StandardCharsets.UTF_8);
	}

	/** Writes a zero-padded UTF-8 string, cut at a whole character so it fits in len-1 bytes. */
	public void putUtf8(int a, int len, String s) {
		byte[] b = fitUtf8(s, len - 1);
		Arrays.fill(data, a, a + len, (byte) 0);
		System.arraycopy(b, 0, data, a, b.length);
	}

	public static byte[] fitUtf8(String s, int max) {
		byte[] b = s.getBytes(StandardCharsets.UTF_8);
		if (b.length <= max) return b;
		int n = max;
		while (n > 0 && (b[n] & 0xC0) == 0x80) n--;
		return Arrays.copyOf(b, n);
	}

	// ---- helpers used by the UI ----
	public Team teamOf(Player p) {
		for (Team t : teams) {
			if (t.indexOf(p.getId()) >= 0) return t;
		}
		return null;
	}

	public List<Team> teamsOf(Player p) {
		List<Team> r = new ArrayList<Team>();
		for (Team t : teams) {
			if (t.indexOf(p.getId()) >= 0) r.add(t);
		}
		return r;
	}

	public List<Player> freeAgents() {
		java.util.HashSet<Integer> used = new java.util.HashSet<Integer>();
		for (Team t : teams) {
			for (int i = 0; i < SQUAD_MAX; i++) {
				int id = t.playerId(i);
				if (id != 0) used.add(id);
			}
		}
		List<Player> r = new ArrayList<Player>();
		for (Player p : players) {
			if (!used.contains(p.getId())) r.add(p);
		}
		return r;
	}

	/** Name of a nationality: the national team with that id, if the file has one. */
	public String nationName(int id) {
		Team t = teamById.get(id);
		if (t != null && id < 300) return t.getName();
		return "#" + id;
	}
}
