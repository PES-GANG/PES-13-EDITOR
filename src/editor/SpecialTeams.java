package editor;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Copa Libertadores team databases, which are kept apart from EDIT.bin:
 * - PES 2013 1.00 (no DLC 6.0): Copa Libertadores 2012 in img\dt04.img (#36, #38, #39, #40, #42, #43).
 * - PES 2013 1.04 + DLC 6.0 (dt0f.img in ProgramData\...\download or img\ or afs2fs):
 *     * Copa Libertadores 2012 (updated) in dt0f.img (#1985, #1987, #1988, #1989, #1991, #1992)
 *     * Copa Libertadores 2013 (new)     in dt0f.img (#1994, #1996, #1997, #1998, #2000, #2001)
 * Changes are saved via kitserver afs2fs or directly to the .img (with automatic backups). See docs/17.
 */
public class SpecialTeams {
	public static final String IMG = "dt04.img", DLC_IMG = "dt0f.img";
	public static final int PLAYERS_ENTRY = 36, TACTICS_ENTRY = 38, NAMES_ENTRY = 39, SQUADS_ENTRY = 40,
			EXTRA_ENTRY = 41, LIST_ENTRY = 42, KITS_ENTRY = 43;
	public static final int DLC12_PINDEX = 1984, DLC12_PLAYERS = 1985, DLC12_TACTICS = 1987, DLC12_NAMES = 1988, DLC12_SQUADS = 1989,
			DLC12_EXTRA = 1990, DLC12_LIST = 1991, DLC12_KITS = 1992;
	public static final int DLC13_PINDEX = 1993, DLC13_PLAYERS = 1994, DLC13_TACTICS = 1996, DLC13_NAMES = 1997, DLC13_SQUADS = 1998,
			DLC13_EXTRA = 1999, DLC13_LIST = 2000, DLC13_KITS = 2001;
	public static final int NAMES = NAMES_ENTRY, LIST = LIST_ENTRY; // kept for compatibility
	public static final int HEAD = 32, REC = 1460, NAME = 72, LANGS = 20, TACTICS_SIZE = 132;
	private static final Charset UTF8 = Charset.forName("UTF-8");

	public final File game;
	public final Afs2fs afs2fs;
	public final String label;       // e.g. "Copa Libertadores 2012" or "Copa Libertadores 2013"
	public final String shortLabel;  // e.g. "Lib 2012" or "Lib 2013"
	public final String imgName;     // "dt04.img" or "dt0f.img"
	public final File imgFile;       // physical .img path (img\dt04.img or ProgramData\...\download\dt0f.img)
	public final String filePrefix;  // "libertadores" or "libertadores2013"
	public final int playerIndexEntry, playersEntry, tacticsEntry, namesEntry, squadsEntry, extraEntry, listEntry, kitsEntry;

	private Afs imgCache;
	private EditFile editFile;
	private byte[] syncedNames;                 // names as last copied to EDIT.bin
	private final java.util.Set<Integer> renamed = new java.util.LinkedHashSet<Integer>(); // pending dt04.img mirror
	private byte[] rawPlayerIndex, rawPlayers, rawTactics, rawNames, rawSquads, rawExtra, rawKits;
	public byte[] playerIndex, players, tactics, names, squads, extra, kits;
	private boolean modPlayerIndex, modPlayers, modTactics, modNames, modSquads, modExtra, modKits;

	public final List<Integer> ids = new ArrayList<Integer>();
	private final List<Integer> nameOffsets = new ArrayList<Integer>();
	public final List<Player> playerList = new ArrayList<Player>();
	public final Map<Integer, Player> playerById = new HashMap<Integer, Player>();
	public final List<Team> teams = new ArrayList<Team>();
	public final Map<Integer, Team> teamById = new HashMap<Integer, Team>();

	/** Finds the DLC 6.0 dt0f.img (containing Libertadores 2013 entry #1997), or null when on 1.00 / no DLC 6.0. */
	public static File findDlc60File(File game) {
		File[] candidates = {
			new File(UpdaterDialog.dlcDownloadDir(), DLC_IMG),
			game == null ? null : new File(new File(game, "img"), DLC_IMG)
		};
		for (File f : candidates) {
			if (f == null || !f.isFile()) continue;
			try {
				Afs a = new Afs(f);
				if (a.count() > DLC13_KITS && a.size[DLC13_NAMES] > 0) return f;
			} catch (IOException e) {
				// ignore
			}
		}
		return null;
	}

	/**
	 * Loads all available Libertadores databases for this installation:
	 * - On 1.04 + DLC 6.0: Copa Libertadores 2012 (dt0f #1985..1992) + Copa Libertadores 2013 (dt0f #1994..2001).
	 * - On 1.00 (no DLC 6.0): Copa Libertadores (dt04 #36..43).
	 */
	public static List<SpecialTeams> loadAll(File game, EditFile editFile) {
		List<SpecialTeams> out = new ArrayList<SpecialTeams>();
		if (game == null) return out;
		File dlc = findDlc60File(game);
		if (dlc != null) {
			try {
				out.add(new SpecialTeams(game, editFile, "Copa Libertadores 2012", "Lib 2012", DLC_IMG, dlc, "libertadores2012",
						DLC12_PINDEX, DLC12_PLAYERS, DLC12_TACTICS, DLC12_NAMES, DLC12_SQUADS, DLC12_EXTRA, DLC12_LIST, DLC12_KITS));
			} catch (IOException e) {
				// fallback below if needed
			}
			try {
				out.add(new SpecialTeams(game, editFile, "Copa Libertadores 2013", "Lib 2013", DLC_IMG, dlc, "libertadores2013",
						DLC13_PINDEX, DLC13_PLAYERS, DLC13_TACTICS, DLC13_NAMES, DLC13_SQUADS, DLC13_EXTRA, DLC13_LIST, DLC13_KITS));
			} catch (IOException e) {
				// ignore
			}
			if (!out.isEmpty()) return out;
		}
		File dt04 = new File(new File(game, "img"), IMG);
		if (dt04.isFile()) {
			try {
				out.add(new SpecialTeams(game, editFile, "Copa Libertadores", "Libertadores", IMG, dt04, "libertadores",
						-1, PLAYERS_ENTRY, TACTICS_ENTRY, NAMES_ENTRY, SQUADS_ENTRY, EXTRA_ENTRY, LIST_ENTRY, KITS_ENTRY));
			} catch (IOException e) {
				// ignore
			}
		}
		return out;
	}

	/** Standalone constructor (default dt04.img Libertadores 2012). */
	public SpecialTeams(File game) throws IOException {
		this(game, null);
	}

	/** Default constructor for dt04.img Libertadores 2012. */
	public SpecialTeams(File game, EditFile editFile) throws IOException {
		this(game, editFile, "Copa Libertadores", "Libertadores", IMG, new File(new File(game, "img"), IMG), "libertadores",
				-1, PLAYERS_ENTRY, TACTICS_ENTRY, NAMES_ENTRY, SQUADS_ENTRY, EXTRA_ENTRY, LIST_ENTRY, KITS_ENTRY);
	}

	public SpecialTeams(File game, EditFile editFile, String label, String shortLabel, String imgName, File imgFile,
			String filePrefix, int playerIndexEntry, int playersEntry, int tacticsEntry, int namesEntry, int squadsEntry,
			int extraEntry, int listEntry, int kitsEntry) throws IOException {
		this.game = game;
		this.afs2fs = new Afs2fs(game);
		this.label = label;
		this.shortLabel = shortLabel;
		this.imgName = imgName;
		this.imgFile = imgFile;
		this.filePrefix = filePrefix;
		this.playerIndexEntry = playerIndexEntry;
		this.playersEntry = playersEntry;
		this.tacticsEntry = tacticsEntry;
		this.namesEntry = namesEntry;
		this.squadsEntry = squadsEntry;
		this.extraEntry = extraEntry;
		this.listEntry = listEntry;
		this.kitsEntry = kitsEntry;

		if (playerIndexEntry >= 0) {
			rawPlayerIndex = readEntry(playerIndexEntry);
			playerIndex = Afs.unpack(rawPlayerIndex);
		}
		if (extraEntry >= 0) {
			rawExtra = readEntry(extraEntry);
			extra = Afs.unpack(rawExtra);
		}
		rawNames = readEntry(namesEntry);
		names = Afs.unpack(rawNames);
		rawSquads = readEntry(squadsEntry);
		squads = Afs.unpack(rawSquads);
		rawKits = readEntry(kitsEntry);
		kits = Afs.unpack(rawKits);
		rawTactics = readEntry(tacticsEntry);
		tactics = Afs.unpack(rawTactics);
		rawPlayers = readEntry(playersEntry);
		players = Afs.unpack(rawPlayers);

		index(editFile);
		this.editFile = editFile;
		syncedNames = names.clone();
		if (ids.isEmpty()) throw new IOException(imgName + " entry " + namesEntry + " has no team names.");
	}

	private byte[] readEntry(int entry) throws IOException {
		File ov = afs2fs.override(imgName, entry);
		if (ov != null) return Files.readAllBytes(ov.toPath());
		return img().raw(entry);
	}

	private Afs img() throws IOException {
		if (imgCache == null) {
			if (imgFile == null || !imgFile.isFile()) throw new IOException("No " + imgName + " at " + imgFile);
			imgCache = new Afs(imgFile);
		}
		return imgCache;
	}

	private int payloadEnd(byte[] buf) {
		if (buf == null || buf.length < HEAD) return 0;
		int sz = EditFile.s32(buf, 12);
		int end = HEAD + sz;
		return end > HEAD && end <= buf.length ? end : buf.length;
	}

	private void index(EditFile editFile) {
		ids.clear();
		nameOffsets.clear();
		playerList.clear();
		playerById.clear();
		teams.clear();
		teamById.clear();

		int pEnd = payloadEnd(players);
		for (int o = HEAD, idx = 0; o + EditFile.PLAYER_SIZE <= pEnd; o += EditFile.PLAYER_SIZE, idx++) {
			int pid = EditFile.s32(players, o);
			if (pid > 0) {
				Player p = new Player(editFile, this, idx, o);
				playerList.add(p);
				playerById.put(pid, p);
			}
		}

		Map<Integer, Integer> squadAdr = new HashMap<Integer, Integer>();
		int sEnd = payloadEnd(squads);
		for (int o = HEAD; o + EditFile.SQUAD_SIZE <= sEnd; o += EditFile.SQUAD_SIZE) {
			int id = EditFile.s32(squads, o);
			if (id > 0 && !squadAdr.containsKey(id)) squadAdr.put(id, o);
		}
		Map<Integer, Integer> kitAdr = new HashMap<Integer, Integer>();
		int kEnd = payloadEnd(kits);
		for (int o = HEAD; o + EditFile.KIT_SIZE <= kEnd; o += EditFile.KIT_SIZE) {
			int id = EditFile.u16(kits, o);
			if (id > 0 && !kitAdr.containsKey(id)) kitAdr.put(id, o);
		}
		Map<Integer, Integer> tacAdr = new HashMap<Integer, Integer>();
		int tEnd = payloadEnd(tactics);
		for (int o = HEAD; o + TACTICS_SIZE <= tEnd; o += TACTICS_SIZE) {
			int id = EditFile.u16(tactics, o);
			if (id > 0 && !tacAdr.containsKey(id)) tacAdr.put(id, o);
		}

		int nEnd = payloadEnd(names);
		for (int o = HEAD; o + REC <= nEnd; o += REC) {
			int id = Afs.le16(names, o + 1444);
			if (id == 0) continue;
			ids.add(id);
			nameOffsets.add(o);
			Integer sa = squadAdr.get(id);
			if (sa != null) {
				Integer ka = kitAdr.get(id);
				Integer ta = tacAdr.get(id);
				Team t = new Team(editFile, this, id, sa, o, ka == null ? -1 : ka, ta == null ? -1 : ta);
				teams.add(t);
				teamById.put(id, t);
			}
		}
	}

	/** Ensures a player's 228-byte record exists in this DB's players entry (sorted by ID). */
	public Player ensurePlayer(Player src) {
		int pid = src.getId();
		Player existing = playerById.get(pid);
		if (existing != null) return existing;
		return insertPlayerRecord(src.file, src.buf(), src.adr, pid);
	}

	/** Creates a brand new player record in this DB's players entry with the given fresh ID (kept sorted by ID). */
	public Player createPlayer(EditFile ef, byte[] rec228, int newId) {
		byte[] copy = rec228.clone();
		EditFile.put32(copy, 0, newId);
		EditFile.put32(copy, 112, newId);
		return insertPlayerRecord(ef, copy, 0, newId);
	}

	private Player insertPlayerRecord(EditFile ef, byte[] srcBuf, int srcOff, int pid) {
		if (pid <= 0) throw new IllegalArgumentException("Invalid player ID: " + pid);
		int oldPayload = EditFile.s32(players, 12);
		int oldEnd = HEAD + oldPayload;
		int recCount = oldPayload / EditFile.PLAYER_SIZE;

		int insIdx = recCount;
		for (int i = 0; i < recCount; i++) {
			int curId = EditFile.s32(players, HEAD + i * EditFile.PLAYER_SIZE);
			if (curId > pid) {
				insIdx = i;
				break;
			}
		}
		int insAdr = HEAD + insIdx * EditFile.PLAYER_SIZE;
		int newPayload = oldPayload + EditFile.PLAYER_SIZE;
		int newLen = ((HEAD + newPayload + 15) / 16) * 16;
		byte[] next = new byte[newLen];
		System.arraycopy(players, 0, next, 0, insAdr);
		System.arraycopy(srcBuf, srcOff, next, insAdr, EditFile.PLAYER_SIZE);
		System.arraycopy(players, insAdr, next, insAdr + EditFile.PLAYER_SIZE, oldEnd - insAdr);
		EditFile.put32(next, 12, newPayload);
		players = next;

		for (Player p : playerList) {
			if (p.adr >= insAdr) {
				p.adr += EditFile.PLAYER_SIZE;
				p.index++;
			}
		}
		Player added = new Player(ef, this, insIdx, insAdr);
		playerList.add(added);
		playerById.put(pid, added);
		modPlayers = true;
		syncPlayerIndex();
		return added;
	}

	/**
	 * Keeps dt0f.img's player-ID index table (#1984 for Lib 2012, #1993 for Lib 2013) 1-to-1 with
	 * the players table (#1985 / #1994). Without this, PES 2013 crashes when loading added players.
	 */
	private void syncPlayerIndex() {
		if (playerIndexEntry < 0 || playerIndex == null) return;
		int pay = EditFile.s32(players, 12);
		int cnt = pay / EditFile.PLAYER_SIZE;
		byte[] sub0 = new byte[cnt * 4];
		for (int i = 0; i < cnt; i++) {
			EditFile.put32(sub0, i * 4, EditFile.s32(players, HEAD + i * EditFile.PLAYER_SIZE));
		}
		byte[] sub1 = new byte[0];
		int c = EditFile.s32(playerIndex, 0);
		if (c >= 2) {
			int o1 = EditFile.s32(playerIndex, 8 + 12);
			int s1 = EditFile.s32(playerIndex, 8 + 12 + 4);
			if (s1 > 0 && o1 >= 0 && o1 + s1 <= playerIndex.length) {
				sub1 = new byte[s1];
				System.arraycopy(playerIndex, o1, sub1, 0, s1);
			}
		}
		int off0 = 32;
		int off1 = ((off0 + sub0.length + 15) / 16) * 16;
		int total = ((off1 + sub1.length + 15) / 16) * 16;
		byte[] out = new byte[total];
		EditFile.put32(out, 0, 2);
		EditFile.put32(out, 4, 8);
		EditFile.put32(out, 8, off0);
		EditFile.put32(out, 12, sub0.length);
		EditFile.put32(out, 16, -16);
		EditFile.put32(out, 20, off1);
		EditFile.put32(out, 24, sub1.length);
		EditFile.put32(out, 28, -16);
		System.arraycopy(sub0, 0, out, off0, sub0.length);
		if (sub1.length > 0) System.arraycopy(sub1, 0, out, off1, sub1.length);
		playerIndex = out;
		modPlayerIndex = true;
	}

	/**
	 * Syncs sub[3] of #41 / #1990 / #1999 (38 x 152 B: 72 B team name + 4 B short name + 76 B internal key, which must be kept) with #39 / #1988 / #1997
	 * so the game displays the updated team name and short name in every Libertadores screen.
	 */
	private void syncExtraNames() {
		if (extraEntry < 0 || extra == null || extra.length < 56) return;
		if (EditFile.s32(extra, 0) < 4) return;
		int o3 = EditFile.s32(extra, 8 + 3 * 12);
		int s3 = EditFile.s32(extra, 8 + 3 * 12 + 4);
		if (o3 <= 0 || o3 + s3 > extra.length) return;
		for (int i = 0; i < ids.size() && (i + 1) * 152 <= s3; i++) {
			int rec = o3 + i * 152;
			EditFile.putUtf8(extra, rec, 72, name(i, 0));
			EditFile.putUtf8(extra, rec + 72, 4, shortName(i));
		}
		modExtra = true;
	}

	/** 20 language names (72 B each) + 4 B short name: the block the game copies into EDIT.bin. */
	private static final int NAME_BLOCK = LANGS * NAME + 4;

	/**
	 * The game shows the names saved in EDIT.bin over the ones in the .img files: EDIT.bin holds byte-exact
	 * copies of each Libertadores name block (team-name table and a second table), so every copy of the old
	 * block is replaced. The change is written with File &gt; Save.
	 */
	private void syncNameCopies() {
		for (int i = 0; i < ids.size(); i++) {
			int o = nameOffsets.get(i), id = ids.get(i);
			byte[] old = java.util.Arrays.copyOfRange(syncedNames, o, o + NAME_BLOCK);
			byte[] now = java.util.Arrays.copyOfRange(names, o, o + NAME_BLOCK);
			if (java.util.Arrays.equals(old, now)) continue;
			renamed.add(id);
			System.arraycopy(now, 0, syncedNames, o, NAME_BLOCK);
			if (editFile == null) continue;
			byte[] d = editFile.data;
			boolean found = false;
			if (old[0] != 0) {
				for (int p = 0; p + NAME_BLOCK <= d.length; p++) {
					if (d[p] != old[0] || !matches(d, p, old)) continue;
					System.arraycopy(now, 0, d, p, NAME_BLOCK);
					p += NAME_BLOCK - 1;
					found = true;
				}
			}
			// a table record that was already out of sync is matched by team id
			for (int k = 0; k < EditFile.TEAM_NAMES_COUNT; k++) {
				int a = EditFile.TEAM_NAMES + k * EditFile.TEAM_NAMES_SIZE;
				if (a + REC <= d.length && Afs.le16(d, a + 1444) == id) {
					System.arraycopy(now, 0, d, a, NAME_BLOCK);
					found = true;
				}
			}
			if (found) editFile.setModified();
		}
	}

	private static boolean matches(byte[] d, int at, byte[] what) {
		for (int k = 0; k < what.length; k++) {
			if (d[at + k] != what[k]) return false;
		}
		return true;
	}

	/** With DLC 6.0 the base dt04.img #39 / #41 keep their own copy of the 2012 names: update renamed teams there. */
	private void mirrorBaseNames(boolean viaAfs2fs) throws IOException {
		if (!DLC_IMG.equals(imgName) || renamed.isEmpty()) return;
		File dt04 = new File(new File(game, "img"), IMG);
		if (!dt04.isFile()) return;
		Afs base = new Afs(dt04);
		byte[][] raw = new byte[2][], data = new byte[2][];
		int[] entries = { NAMES_ENTRY, EXTRA_ENTRY };
		for (int k = 0; k < 2; k++) {
			File ov = viaAfs2fs ? afs2fs.override(IMG, entries[k]) : null;
			raw[k] = ov != null ? Files.readAllBytes(ov.toPath()) : base.raw(entries[k]);
			data[k] = Afs.unpack(raw[k]).clone();
		}
		boolean[] changed = new boolean[2];
		for (int i = 0; i < ids.size(); i++) {
			if (!renamed.contains(ids.get(i))) continue;
			for (int o = HEAD; o + REC <= data[0].length; o += REC) {
				if (Afs.le16(data[0], o + 1444) == ids.get(i)) {
					System.arraycopy(names, nameOffsets.get(i), data[0], o, NAME_BLOCK);
					changed[0] = true;
				}
			}
			if (extra == null || EditFile.s32(extra, 0) < 4 || EditFile.s32(data[1], 0) < 4) continue;
			int from = EditFile.s32(extra, 8 + 3 * 12) + i * 152;
			int at = EditFile.s32(data[1], 8 + 3 * 12), len = EditFile.s32(data[1], 8 + 3 * 12 + 4);
			byte[] key = java.util.Arrays.copyOfRange(extra, from + 76, from + 152);
			for (int r = at; key[0] != 0 && r + 152 <= at + len; r += 152) {
				if (matches(data[1], r + 76, key)) {
					System.arraycopy(extra, from, data[1], r, 76);
					changed[1] = true;
				}
			}
		}
		for (int k = 0; k < 2; k++) {
			if (!changed[k]) continue;
			byte[] out = Afs.repackLike(raw[k], data[k]);
			if (viaAfs2fs) {
				afs2fs.write(IMG, entries[k], "libertadores-base", out);
			} else {
				if (out.length > base.availableInPlace(entries[k])) throw new IOException(IMG + " #" + entries[k] + " does not fit in place.");
				base.writeEntry(entries[k], out, new File(new File(game, "editor-img-backups"), IMG));
			}
		}
		renamed.clear();
	}

	// ---- dirty flags ----
	public void markPlayersModified() { modPlayers = true; }
	public void markTacticsModified() { modTactics = true; }
	public void markNamesModified() { modNames = true; modExtra = true; syncNameCopies(); }
	public void markSquadsModified() { modSquads = true; }
	public void markKitsModified() { modKits = true; }

	public boolean isModified() {
		return modPlayerIndex || modPlayers || modTactics || modNames || modSquads || modExtra || modKits;
	}

	public boolean canWrite() {
		return afs2fs.available() && afs2fs.writeRoot() != null;
	}

	/** Saves only the modified entries of this DB to afs2fs; returns the list of files written. */
	public List<File> saveAll() throws IOException {
		List<File> written = new ArrayList<File>();
		if (!isModified()) return written;
		if (!canWrite()) throw new IOException("The game folder has no kitserver/afs2fs to write " + label + " changes to.");
		if (modNames) {
			syncExtraNames();
			mirrorBaseNames(true);
		}
		if (modPlayerIndex && playerIndexEntry >= 0) {
			File f = afs2fs.write(imgName, playerIndexEntry, filePrefix + "-pindex", Afs.repackLike(rawPlayerIndex, playerIndex));
			rawPlayerIndex = Files.readAllBytes(f.toPath());
			modPlayerIndex = false;
			written.add(f);
		}
		if (modPlayers) {
			File f = afs2fs.write(imgName, playersEntry, filePrefix + "-players", Afs.repackLike(rawPlayers, players));
			rawPlayers = Files.readAllBytes(f.toPath());
			modPlayers = false;
			written.add(f);
		}
		if (modTactics) {
			File f = afs2fs.write(imgName, tacticsEntry, filePrefix + "-tactics", Afs.repackLike(rawTactics, tactics));
			rawTactics = Files.readAllBytes(f.toPath());
			modTactics = false;
			written.add(f);
		}
		if (modNames) {
			File f = afs2fs.write(imgName, namesEntry, filePrefix + "-names", Afs.repackLike(rawNames, names));
			rawNames = Files.readAllBytes(f.toPath());
			modNames = false;
			written.add(f);
		}
		if (modExtra && extraEntry >= 0 && extra != null) {
			File f = afs2fs.write(imgName, extraEntry, filePrefix + "-extra", Afs.repackLike(rawExtra, extra));
			rawExtra = Files.readAllBytes(f.toPath());
			modExtra = false;
			written.add(f);
		}
		if (modSquads) {
			File f = afs2fs.write(imgName, squadsEntry, filePrefix + "-squads", Afs.repackLike(rawSquads, squads));
			rawSquads = Files.readAllBytes(f.toPath());
			modSquads = false;
			written.add(f);
		}
		if (modKits) {
			File f = afs2fs.write(imgName, kitsEntry, filePrefix + "-kits", Afs.repackLike(rawKits, kits));
			rawKits = Files.readAllBytes(f.toPath());
			modKits = false;
			written.add(f);
		}
		return written;
	}

	public File imgBackupDir() {
		return new File(new File(game, "editor-img-backups"), imgName);
	}

	public boolean canWriteDirect() {
		return imgFile != null && imgFile.isFile();
	}

	/** Saves only the modified entries directly into imgFile (dt04.img or download\dt0f.img) with backups. */
	public List<Integer> saveDirectToImg() throws IOException {
		List<Integer> written = new ArrayList<Integer>();
		if (!isModified()) return written;
		Afs afs = img();
		File bak = imgBackupDir();
		if (modNames) {
			syncExtraNames();
			mirrorBaseNames(false);
		}
		if (modPlayerIndex && playerIndexEntry >= 0) {
			byte[] p = Afs.repackLike(rawPlayerIndex, playerIndex);
			afs.writeEntry(playerIndexEntry, p, bak);
			rawPlayerIndex = p;
			modPlayerIndex = false;
			written.add(playerIndexEntry);
		}
		if (modPlayers) {
			byte[] p = Afs.repackLike(rawPlayers, players);
			afs.writeEntry(playersEntry, p, bak);
			rawPlayers = p;
			modPlayers = false;
			written.add(playersEntry);
		}
		if (modTactics) {
			byte[] p = Afs.repackLike(rawTactics, tactics);
			afs.writeEntry(tacticsEntry, p, bak);
			rawTactics = p;
			modTactics = false;
			written.add(tacticsEntry);
		}
		if (modNames) {
			byte[] p = Afs.repackLike(rawNames, names);
			afs.writeEntry(namesEntry, p, bak);
			rawNames = p;
			modNames = false;
			written.add(namesEntry);
		}
		if (modExtra && extraEntry >= 0 && extra != null) {
			byte[] p = Afs.repackLike(rawExtra, extra);
			afs.writeEntry(extraEntry, p, bak);
			rawExtra = p;
			modExtra = false;
			written.add(extraEntry);
		}
		if (modSquads) {
			byte[] p = Afs.repackLike(rawSquads, squads);
			afs.writeEntry(squadsEntry, p, bak);
			rawSquads = p;
			modSquads = false;
			written.add(squadsEntry);
		}
		if (modKits) {
			byte[] p = Afs.repackLike(rawKits, kits);
			afs.writeEntry(kitsEntry, p, bak);
			rawKits = p;
			modKits = false;
			written.add(kitsEntry);
		}
		return written;
	}

	private int[] allEntries() {
		if (playerIndexEntry >= 0) return new int[] { playerIndexEntry, playersEntry, tacticsEntry, namesEntry, squadsEntry, extraEntry, kitsEntry };
		return new int[] { playersEntry, tacticsEntry, namesEntry, squadsEntry, extraEntry, kitsEntry };
	}

	/** Restores all afs2fs overrides and any direct .img backups for this DB's 5 entries. */
	public List<File> restoreAll() throws IOException {
		List<File> restored = new ArrayList<File>();
		for (int e : allEntries()) {
			File f = afs2fs.remove(imgName, e);
			if (f != null) restored.add(f);
		}
		File bak = imgBackupDir();
		if (bak.isDirectory() && canWriteDirect()) {
			Afs afs = img();
			for (int e : allEntries()) {
				if (afs.restoreEntry(e, bak)) restored.add(new File(bak, e + ".bin"));
			}
		}
		if (DLC_IMG.equals(imgName)) { // the name mirror in the base dt04.img
			File dt04 = new File(new File(game, "img"), IMG);
			File bak04 = new File(new File(game, "editor-img-backups"), IMG);
			for (int e : new int[] { NAMES_ENTRY, EXTRA_ENTRY }) {
				File f = afs2fs.remove(IMG, e);
				if (f != null) restored.add(f);
				if (dt04.isFile() && new Afs(dt04).restoreEntry(e, bak04)) restored.add(new File(bak04, e + ".bin"));
			}
		}
		return restored;
	}

	public int overrideCount() {
		int n = 0;
		for (int e : allEntries()) {
			if (afs2fs.override(imgName, e) != null) n++;
		}
		return n;
	}

	public int directBackupCount() {
		int n = 0;
		File bak = imgBackupDir();
		for (int e : allEntries()) {
			if (new File(bak, e + ".bin").isFile()) n++;
		}
		return n;
	}

	// ---- helpers for SpecialTeamsDialog ----
	public int count() {
		return ids.size();
	}

	public String name(int i, int lang) {
		int o = nameOffsets.get(i) + lang * NAME;
		int n = 0;
		while (n < NAME && names[o + n] != 0) n++;
		return new String(names, o, n, UTF8);
	}

	public String shortName(int i) {
		int o = nameOffsets.get(i) + 1440;
		int n = 0;
		while (n < 4 && names[o + n] != 0) n++;
		return new String(names, o, n, UTF8);
	}

	private void put(int o, int len, String s) {
		byte[] b = s.getBytes(UTF8);
		int n = Math.min(b.length, len - 1);
		while (n > 0 && n < b.length && (b[n] & 0xC0) == 0x80) n--;
		for (int k = 0; k < len; k++) names[o + k] = k < n ? b[k] : 0;
	}

	public void setName(int i, String s) {
		for (int l = 0; l < LANGS; l++) {
			if (l == 5 || l == 12 || l == 13) continue;
			put(nameOffsets.get(i) + l * NAME, NAME, s);
		}
		markNamesModified();
	}

	public void setShortName(int i, String s) {
		put(nameOffsets.get(i) + 1440, 4, s.toUpperCase());
		markNamesModified();
	}

	public File save() throws IOException {
		modNames = true;
		List<File> fs = saveAll();
		return fs.isEmpty() ? afs2fs.override(imgName, namesEntry) : fs.get(fs.size() - 1);
	}

	public File restore() throws IOException {
		return afs2fs.remove(imgName, namesEntry);
	}

	public File override() {
		return afs2fs.override(imgName, namesEntry);
	}

	public String toString() {
		return label + " (" + imgName + " #" + namesEntry + ")";
	}
}
