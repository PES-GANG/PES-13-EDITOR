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
	/** First Copa Libertadores DB (kept for compatibility). */
	public SpecialTeams libertadores;
	/** All loaded Copa Libertadores DBs: [Lib 2012] on 1.00, or [Lib 2012, Lib 2013] on 1.04 + DLC 6.0. */
	public final List<SpecialTeams> libertadoresList = new ArrayList<SpecialTeams>();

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
			if (id > 0) {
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
		attachLibertadores();
	}

	/** Loads Copa Libertadores DBs (dt04.img on 1.00; dt0f.img Lib 2012 + Lib 2013 on 1.04 + DLC 6.0). */
	public boolean loadLibertadores(File game) {
		libertadoresList.clear();
		libertadores = null;
		detachLibertadores();
		if (game == null) return false;
		List<SpecialTeams> loaded = SpecialTeams.loadAll(game, this);
		if (loaded.isEmpty()) return false;
		libertadoresList.addAll(loaded);
		libertadores = loaded.get(0);
		attachLibertadores();
		return true;
	}

	private void detachLibertadores() {
		for (int i = teams.size() - 1; i >= 0; i--) {
			Team t = teams.get(i);
			if (t.isLibertadores()) {
				teams.remove(i);
				if (teamById.get(t.id) == t) teamById.remove(t.id);
			}
		}
	}

	private void attachLibertadores() {
		for (SpecialTeams st : libertadoresList) {
			for (Team t : st.teams) {
				teams.add(t);
				if (!teamById.containsKey(t.id)) teamById.put(t.id, t);
			}
		}
	}

	/** Returns an unused player ID (preferring 50000..65534 so it fits u16 and stays above original DB IDs). */
	public int nextFreePlayerId() {
		for (int id = 50000; id < 65535; id++) {
			if (!hasPlayerId(id)) return id;
		}
		int max = 65535;
		for (int id : playerById.keySet()) if (id > max && id < 0x70000000) max = id;
		for (SpecialTeams st : libertadoresList) {
			for (int id : st.playerById.keySet()) if (id > max && id < 0x70000000) max = id;
		}
		int id = max + 1;
		while (hasPlayerId(id)) id++;
		return id;
	}

	private boolean hasPlayerId(int id) {
		if (playerById.containsKey(id)) return true;
		for (SpecialTeams st : libertadoresList) {
			if (st.playerById.containsKey(id)) return true;
		}
		return false;
	}

	/** Creates a new player in the first empty EDIT.bin slot (out of 12,000) with a fresh ID, or null if full. */
	public Player createPlayer(byte[] rec228) {
		for (int i = 0; i < PLAYER_COUNT; i++) {
			int adr = PLAYERS + i * PLAYER_SIZE;
			if (s32(adr) <= 0) {
				int id = nextFreePlayerId();
				System.arraycopy(rec228, 0, data, adr, PLAYER_SIZE);
				put32(adr, id);
				put32(adr + 112, id);
				Player added = new Player(this, i);
				players.add(added);
				playerById.put(id, added);
				setModified();
				return added;
			}
		}
		return null;
	}

	/**
	 * Ensures a player's 228-byte record exists in EDIT.bin (used when transferring a Libertadores-only
	 * player into a regular EDIT.bin team). Returns null only if all 12,000 player slots are full.
	 */
	public Player ensurePlayer(Player src) {
		int pid = src.getId();
		Player existing = playerById.get(pid);
		if (existing != null) return existing;
		for (int i = 0; i < PLAYER_COUNT; i++) {
			int adr = PLAYERS + i * PLAYER_SIZE;
			if (s32(adr) <= 0) {
				System.arraycopy(src.buf(), src.adr, data, adr, PLAYER_SIZE);
				Player added = new Player(this, i);
				players.add(added);
				playerById.put(pid, added);
				setModified();
				return added;
			}
		}
		return null;
	}

	/** All players: EDIT.bin players plus Libertadores-only players (no duplicate IDs). */
	public List<Player> allPlayers() {
		if (libertadoresList.isEmpty()) return players;
		List<Player> r = new ArrayList<Player>(players);
		java.util.Set<Integer> seen = new java.util.HashSet<Integer>(playerById.keySet());
		for (SpecialTeams st : libertadoresList) {
			for (Player p : st.playerList) {
				if (seen.add(p.getId())) r.add(p);
			}
		}
		return r;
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

	public boolean isEditModified() {
		return modified;
	}

	public boolean isLibertadoresModified() {
		for (SpecialTeams st : libertadoresList) {
			if (st.isModified()) return true;
		}
		return false;
	}

	public boolean isModified() {
		return modified || isLibertadoresModified();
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
	public static int u8(byte[] d, int a) {
		return d[a] & 0xFF;
	}

	public static int u16(byte[] d, int a) {
		return (d[a] & 0xFF) | ((d[a + 1] & 0xFF) << 8);
	}

	public static int s32(byte[] d, int a) {
		return (d[a] & 0xFF) | ((d[a + 1] & 0xFF) << 8) | ((d[a + 2] & 0xFF) << 16)
				| ((d[a + 3] & 0xFF) << 24);
	}

	public static void put8(byte[] d, int a, int v) {
		d[a] = (byte) v;
	}

	public static void put16(byte[] d, int a, int v) {
		d[a] = (byte) v;
		d[a + 1] = (byte) (v >> 8);
	}

	public static void put32(byte[] d, int a, int v) {
		for (int i = 0; i < 4; i++) d[a + i] = (byte) (v >> (8 * i));
	}

	public static String utf8(byte[] d, int a, int len) {
		int n = 0;
		while (n < len && d[a + n] != 0) n++;
		return new String(d, a, n, StandardCharsets.UTF_8);
	}

	public static void putUtf8(byte[] d, int a, int len, String s) {
		byte[] b = fitUtf8(s, len - 1);
		Arrays.fill(d, a, a + len, (byte) 0);
		System.arraycopy(b, 0, d, a, b.length);
	}

	public int u8(int a) {
		return u8(data, a);
	}

	public int u16(int a) {
		return u16(data, a);
	}

	public int s32(int a) {
		return s32(data, a);
	}

	public void put8(int a, int v) {
		put8(data, a, v);
	}

	public void put16(int a, int v) {
		put16(data, a, v);
	}

	public void put32(int a, int v) {
		put32(data, a, v);
	}

	public String utf8(int a, int len) {
		return utf8(data, a, len);
	}

	/** Writes a zero-padded UTF-8 string, cut at a whole character so it fits in len-1 bytes. */
	public void putUtf8(int a, int len, String s) {
		putUtf8(data, a, len, s);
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
		for (Player p : allPlayers()) {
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
