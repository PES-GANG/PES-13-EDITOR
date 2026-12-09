package editor;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Creates a club as a copy of another one (knowledge doc 32, checked in game). A new team needs:
 * its records in the add-on database (dt0f.img #1978..1981 and #1983, written through afs2fs), a place in the
 * team selection table, and name, squad, kits and tactics records in EDIT.bin, kept in id order.
 */
public class NewTeam {
	private static final String IMG = "dt0f.img";
	private static final int FIRST_ID = 3000, LAST_ID = 3999;
	/** Database entries with one list of fixed-size records: {entry, record size, offset of the team id}. */
	private static final int[][] LISTS = { { 1978, 132, 0 }, { 1979, 1460, 1444 }, { 1980, 164, 0 }, { 1983, 316, 0 } };
	/** Entry 1981 has four parallel lists; the first one starts with the team id. */
	private static final int MASTER = 1981;
	private static final int[] MASTER_SIZES = { 20, 12, 8, 152 };

	/** Ids of the teams of the add-on database: only these can be copied. */
	public static Set<Integer> databaseIds(File game) throws IOException {
		byte[] first = TexContainer.parse(Afs.unpack(raw(game, MASTER))).item(0);
		Set<Integer> ids = new HashSet<Integer>();
		for (int i = 0; i + MASTER_SIZES[0] <= first.length; i += MASTER_SIZES[0]) ids.add(Afs.le16(first, i));
		return ids;
	}

	private static byte[] raw(File game, int entry) throws IOException {
		File ov = new Afs2fs(game).override(IMG, entry);
		if (ov != null) return Files.readAllBytes(ov.toPath());
		File img = new File(new File(game, "img"), IMG);
		if (!img.isFile()) throw new IOException("img\\dt0f.img was not found: creating teams needs the add-on data (DLC).");
		Afs afs = new Afs(img);
		if (entry >= afs.count() || afs.size[entry] <= 0) {
			throw new IOException("This dt0f.img has no team database: update the add-on data (Tools > PES 2013 Updater).");
		}
		return afs.raw(entry);
	}

	private static byte[] append(byte[] list, int size, byte[] record) {
		byte[] out = Arrays.copyOf(list, list.length / size * size + size);
		System.arraycopy(record, 0, out, out.length - size, size);
		return out;
	}

	private static byte[] copyOf(byte[] list, int size, int idAt, int id) throws IOException {
		for (int a = 0; a + size <= list.length; a += size) {
			if (Afs.le16(list, a + idAt) == id) return Arrays.copyOfRange(list, a, a + size);
		}
		throw new IOException("Team " + id + " is not in the add-on database, it cannot be copied.");
	}

	/** Writes the 20 language names, the short name and the id into a team name record. */
	private static void rename(byte[] d, int a, int sourceId, int id, String name, String shortName) {
		for (int k = 0; k < EditFile.LANGS; k++) EditFile.putUtf8(d, a + k * EditFile.NAME_LEN, EditFile.NAME_LEN, name);
		EditFile.putUtf8(d, a + 1440, 4, shortName);
		EditFile.put16(d, a + 1444, id);
		if (EditFile.u16(d, a + 1456) == sourceId) EditFile.put16(d, a + 1456, id);
	}

	/** The next id after the teams already created, free in the database, the EDIT.bin and the selection table. */
	static int freeId(EditFile file, Set<Integer> database, List<List<Integer>> groups) throws IOException {
		Set<Integer> used = new HashSet<Integer>();
		for (int id : database) used.add(id & 0x3FFF); // 0x4000 marks the Libertadores records
		for (List<Integer> g : groups) used.addAll(g);
		for (int i = 0; i < EditFile.TEAM_NAMES_COUNT; i++) used.add(file.u16(EditFile.TEAM_NAMES + i * EditFile.TEAM_NAMES_SIZE + 1444));
		for (int i = 0; i < EditFile.TEAM_COUNT; i++) used.add(file.u16(EditFile.SQUADS + i * EditFile.SQUAD_SIZE));
		int id = FIRST_ID;
		for (int u : used) {
			if (u >= id && u <= LAST_ID) id = u + 1;
		}
		if (id > LAST_ID) throw new IOException("There are no free team ids left.");
		return id;
	}

	/** Number of name records in use (up to the last one with an id). */
	private static int namesUsed(EditFile file) {
		for (int i = EditFile.TEAM_NAMES_COUNT - 1; i >= 0; i--) {
			int id = file.u16(EditFile.TEAM_NAMES + i * EditFile.TEAM_NAMES_SIZE + 1444);
			if (id != 0 && id != 0xFFFF) return i + 1;
		}
		return 0;
	}

	/**
	 * Where a name record goes: the table starts with the national teams and clubs in id order, followed by the
	 * Libertadores clubs (the ids drop back). The game only finds a name that is inside that first run.
	 */
	private static int namePlace(EditFile file, int id, int used) {
		int end = used;
		for (int i = 100; i + 1 < used; i++) {
			if (nameId(file, i + 1) < nameId(file, i) - 1000) {
				end = i + 1;
				break;
			}
		}
		for (int i = 100; i < end; i++) {
			if (nameId(file, i) > id) return i;
		}
		return end;
	}

	private static int nameId(EditFile file, int i) {
		return file.u16(EditFile.TEAM_NAMES + i * EditFile.TEAM_NAMES_SIZE + 1444);
	}

	/** Slots in use of a squad, kit or tactics table (free ones have id 0xFFFF). */
	private static int slotsUsed(EditFile file, int base, int size) throws IOException {
		for (int i = 0; i < EditFile.TEAM_COUNT; i++) {
			if (file.u16(base + i * size) == 0xFFFF) return i;
		}
		throw new IOException("EDIT.bin has no room for more teams.");
	}

	/** Makes room at a place by moving the records from there to the last used one. */
	private static int open(byte[] d, int base, int size, int at, int used) {
		int a = base + at * size;
		System.arraycopy(d, a, d, a + size, (used - at) * size);
		return a;
	}

	/** Inserts a copy of a record, in id order; returns its address. */
	private static int insert(EditFile file, int base, int size, byte[] record, int id) throws IOException {
		int used = slotsUsed(file, base, size);
		int at = 0;
		while (at < used && file.u16(base + at * size) < id) at++;
		int a = open(file.data, base, size, at, used);
		System.arraycopy(record, 0, file.data, a, size);
		file.put16(a, id);
		return a;
	}

	/**
	 * Creates the team and puts it at the end of a league of the team selection. The game files are written now
	 * (through afs2fs); the EDIT.bin changes stay in memory until it is saved. Team objects of the file are
	 * rebuilt. Returns the new team id.
	 */
	public static int create(File game, EditFile file, Team source, String name, String shortName, int group) throws IOException {
		name = name.trim();
		shortName = shortName.trim().toUpperCase();
		if (name.isEmpty() || shortName.isEmpty()) throw new IOException("Write the name and the short name.");
		if (source.isLibertadores() || source.nameAdr < 0 || source.kitAdr < 0 || source.tacticsAdr < 0) {
			throw new IOException(source.getName() + " cannot be copied, choose another team.");
		}
		if (Leagues.fromPatch(game) != null) {
			throw new IOException("This patch takes its team selection from Server\\Files\\leagues, not from the game table.");
		}
		Afs2fs fs = new Afs2fs(game);
		if (!fs.available()) throw new IOException("Kitserver afs2fs is required (Tools > Kitserver).");
		List<List<Integer>> groups = GameTable.read(game, false);
		Set<Integer> database = databaseIds(game);
		int id = freeId(file, database, groups);
		int from = source.id;

		// build everything before writing anything
		int[] entries = new int[LISTS.length + 1];
		byte[][] built = new byte[LISTS.length + 1][];
		for (int k = 0; k < LISTS.length; k++) {
			int entry = LISTS[k][0], size = LISTS[k][1], idAt = LISTS[k][2];
			byte[] b = raw(game, entry);
			TexContainer c = TexContainer.parse(Afs.unpack(b));
			byte[] list = c.item(0);
			byte[] record = copyOf(list, size, idAt, from);
			if (entry == 1979) rename(record, 0, from, id, name, shortName);
			else EditFile.put16(record, idAt, id);
			c.replace(0, append(list, size, record));
			entries[k] = entry;
			built[k] = Afs.repackLike(b, c.data);
		}
		byte[] b = raw(game, MASTER);
		TexContainer c = TexContainer.parse(Afs.unpack(b));
		byte[] first = c.item(0);
		int row = -1;
		for (int i = 0; (i + 1) * MASTER_SIZES[0] <= first.length; i++) {
			if (Afs.le16(first, i * MASTER_SIZES[0]) == from) row = i;
		}
		if (row < 0) throw new IOException(source.getName() + " is not in the add-on database, it cannot be copied.");
		for (int j = 0; j < MASTER_SIZES.length; j++) {
			int size = MASTER_SIZES[j];
			byte[] list = c.item(j);
			byte[] record = Arrays.copyOfRange(list, row * size, (row + 1) * size);
			if (j == 0) EditFile.put16(record, 0, id);
			if (j == 3) {
				EditFile.putUtf8(record, 0, 70, name);
				EditFile.putUtf8(record, 70, 4, shortName);
				EditFile.putUtf8(record, 74, 70, name);
			}
			c.replace(j, append(list, size, record));
		}
		entries[LISTS.length] = MASTER;
		built[LISTS.length] = Afs.repackLike(b, c.data);

		int names = namesUsed(file);
		if (names >= EditFile.TEAM_NAMES_COUNT) throw new IOException("EDIT.bin has no room for more team names.");
		byte[] nameRec = Arrays.copyOfRange(file.data, source.nameAdr, source.nameAdr + EditFile.TEAM_NAMES_SIZE);
		byte[] squad = Arrays.copyOfRange(file.data, source.squadAdr, source.squadAdr + EditFile.SQUAD_SIZE);
		byte[] kit = Arrays.copyOfRange(file.data, source.kitAdr, source.kitAdr + EditFile.KIT_SIZE);
		byte[] tactics = Arrays.copyOfRange(file.data, source.tacticsAdr, source.tacticsAdr + EditFile.TACTICS_SIZE);
		slotsUsed(file, EditFile.SQUADS, EditFile.SQUAD_SIZE);
		slotsUsed(file, EditFile.KITS, EditFile.KIT_SIZE);
		slotsUsed(file, EditFile.TACTICS, EditFile.TACTICS_SIZE);

		for (int k = 0; k < built.length; k++) fs.write(IMG, entries[k], "newteams", built[k]);
		groups.get(group).add(id);
		GameTable.write(game, groups);

		int a = open(file.data, EditFile.TEAM_NAMES, EditFile.TEAM_NAMES_SIZE, namePlace(file, id, names), names);
		System.arraycopy(nameRec, 0, file.data, a, EditFile.TEAM_NAMES_SIZE);
		rename(file.data, a, from, id, name, shortName);
		insert(file, EditFile.SQUADS, EditFile.SQUAD_SIZE, squad, id);
		insert(file, EditFile.KITS, EditFile.KIT_SIZE, kit, id);
		a = insert(file, EditFile.TACTICS, EditFile.TACTICS_SIZE, tactics, id);
		for (int k = 0; k < EditFile.LANGS; k++) file.putUtf8(a + 2 + k * EditFile.NAME_LEN, EditFile.NAME_LEN, name);
		file.putUtf8(a + 1442, 4, shortName);
		file.setModified();
		file.index();
		return id;
	}
}
