package editor;

import java.awt.Color;

/** A team: squad record plus (when present) its name, kit and tactics records, all matched by team id. */
public class Team {
	public static final String[] LANG_NAMES = { "Lang 0", "Lang 1", "Lang 2", "Lang 3", "Lang 4", "Japanese",
			"Lang 6", "Lang 7", "Lang 8", "Lang 9", "Lang 10", "Lang 11", "Russian", "Greek", "Lang 14", "Lang 15",
			"Lang 16", "Lang 17", "Lang 18", "Lang 19" };
	public static final String[] KIT_NAMES = { "Goalkeeper", "Home", "Away" };

	public final EditFile file;
	public final SpecialTeams special;
	public final int id;
	public final int squadAdr;
	public final int nameAdr;
	public final int kitAdr;
	public final int tacticsAdr;

	public Team(EditFile file, int id, int squadAdr, int nameAdr, int kitAdr, int tacticsAdr) {
		this(file, null, id, squadAdr, nameAdr, kitAdr, tacticsAdr);
	}

	public Team(EditFile file, SpecialTeams special, int id, int squadAdr, int nameAdr, int kitAdr, int tacticsAdr) {
		this.file = file;
		this.special = special;
		this.id = id;
		this.squadAdr = squadAdr;
		this.nameAdr = nameAdr;
		this.kitAdr = kitAdr;
		this.tacticsAdr = tacticsAdr;
	}

	public boolean isLibertadores() {
		return special != null;
	}

	public byte[] nameBuf() {
		return special != null ? special.names : file.data;
	}

	public byte[] squadBuf() {
		return special != null ? special.squads : file.data;
	}

	public byte[] kitBuf() {
		return special != null ? special.kits : file.data;
	}

	public byte[] tacticsBuf() {
		return special != null ? special.tactics : file.data;
	}

	public void markNameModified() {
		if (special != null) special.markNamesModified();
		else if (file != null) file.setModified();
	}

	public void markSquadModified() {
		if (special != null) special.markSquadsModified();
		else if (file != null) file.setModified();
	}

	public void markKitModified() {
		if (special != null) special.markKitsModified();
		else if (file != null) file.setModified();
	}

	public void markTacticsModified() {
		if (special != null) special.markTacticsModified();
		else if (file != null) file.setModified();
	}

	// ---- names ----
	public String getName() {
		if (nameAdr < 0) return "Team " + id;
		String s = getName(0);
		return s.isEmpty() ? "Team " + id : s;
	}

	public String getName(int lang) {
		if (nameAdr < 0) return "";
		return EditFile.utf8(nameBuf(), nameAdr + lang * EditFile.NAME_LEN, EditFile.NAME_LEN);
	}

	public void setName(int lang, String s) {
		if (nameAdr < 0) return;
		EditFile.putUtf8(nameBuf(), nameAdr + lang * EditFile.NAME_LEN, EditFile.NAME_LEN, s);
		markNameModified();
	}

	/** Sets every language that uses Latin letters (all but Japanese, Russian and Greek). */
	public void setLatinNames(String s) {
		for (int i = 0; i < EditFile.LANGS; i++) {
			if (i == 5 || i == 12 || i == 13) continue;
			setName(i, s);
		}
	}

	public String getShortName() {
		return nameAdr < 0 ? "" : EditFile.utf8(nameBuf(), nameAdr + 1440, 4);
	}

	public void setShortName(String s) {
		if (nameAdr < 0) return;
		EditFile.putUtf8(nameBuf(), nameAdr + 1440, 4, s);
		markNameModified();
	}

	public Color getSupporterColor(int i) {
		return nameAdr < 0 ? Color.GRAY : rgb555(EditFile.u16(nameBuf(), nameAdr + 1448 + 2 * i));
	}

	public void setSupporterColor(int i, Color c) {
		if (nameAdr < 0) return;
		byte[] d = nameBuf();
		EditFile.put16(d, nameAdr + 1448 + 2 * i, toRgb555(c, EditFile.u16(d, nameAdr + 1448 + 2 * i)));
		markNameModified();
	}

	// ---- squad ----
	public int playerId(int slot) {
		return EditFile.s32(squadBuf(), squadAdr + 4 + 4 * slot);
	}

	public int number(int slot) {
		return EditFile.u8(squadBuf(), squadAdr + 132 + slot);
	}

	public void setNumber(int slot, int n) {
		EditFile.put8(squadBuf(), squadAdr + 132 + slot, n);
		markSquadModified();
	}

	public int size() {
		int n = 0;
		for (int i = 0; i < EditFile.SQUAD_MAX; i++) {
			if (playerId(i) > 0) n++;
		}
		return n;
	}

	public int indexOf(int playerId) {
		for (int i = 0; i < EditFile.SQUAD_MAX; i++) {
			if (playerId(i) == playerId) return i;
		}
		return -1;
	}

	public Player player(int slot) {
		int pid = playerId(slot);
		if (pid <= 0) return null;
		if (special != null) {
			Player p = special.playerById.get(pid);
			if (p != null) return p;
		}
		return file == null ? null : file.playerById.get(pid);
	}

	/** Adds at the first empty slot with the lowest free shirt number; returns the slot or -1 if full. */
	public int add(Player p) {
		if (indexOf(p.getId()) >= 0) return indexOf(p.getId());
		if (special != null) special.ensurePlayer(p);
		else if (file != null && !file.playerById.containsKey(p.getId())) {
			if (file.ensurePlayer(p) == null) return -1;
		}
		byte[] d = squadBuf();
		for (int i = 0; i < EditFile.SQUAD_MAX; i++) {
			if (playerId(i) <= 0) {
				EditFile.put32(d, squadAdr + 4 + 4 * i, p.getId());
				setNumber(i, freeNumber());
				markSquadModified();
				return i;
			}
		}
		return -1;
	}

	private int freeNumber() {
		boolean[] used = new boolean[256];
		for (int i = 0; i < EditFile.SQUAD_MAX; i++) {
			if (playerId(i) != 0) used[number(i)] = true;
		}
		for (int n = 1; n < 100; n++) {
			if (!used[n]) return n;
		}
		return 99;
	}

	/** Removes the player and moves the following ones up, so the squad has no gaps. */
	public boolean remove(Player p) {
		int s = indexOf(p.getId());
		if (s < 0) return false;
		byte[] d = squadBuf();
		for (int i = s; i < EditFile.SQUAD_MAX - 1; i++) {
			EditFile.put32(d, squadAdr + 4 + 4 * i, playerId(i + 1));
			EditFile.put8(d, squadAdr + 132 + i, number(i + 1));
		}
		EditFile.put32(d, squadAdr + 4 + 4 * (EditFile.SQUAD_MAX - 1), 0);
		EditFile.put8(d, squadAdr + 132 + EditFile.SQUAD_MAX - 1, 0);
		markSquadModified();
		return true;
	}

	/** Puts another player in the same slot (keeps the shirt number). */
	public void replace(int slot, Player p) {
		if (special != null) special.ensurePlayer(p);
		else if (file != null && !file.playerById.containsKey(p.getId())) file.ensurePlayer(p);
		EditFile.put32(squadBuf(), squadAdr + 4 + 4 * slot, p.getId());
		markSquadModified();
	}

	public void swapSlots(int a, int b) {
		int ia = playerId(a), ib = playerId(b);
		int na = number(a), nb = number(b);
		byte[] d = squadBuf();
		EditFile.put32(d, squadAdr + 4 + 4 * a, ib);
		EditFile.put32(d, squadAdr + 4 + 4 * b, ia);
		EditFile.put8(d, squadAdr + 132 + a, nb);
		EditFile.put8(d, squadAdr + 132 + b, na);
		markSquadModified();
	}

	// ---- kits ----
	public boolean hasKits() {
		return kitAdr >= 0;
	}

	private int kitBase(int kit) {
		return kitAdr + 4 + kit * 104;
	}

	public Color getShirtColor(int kit, int i) {
		return rgb555(EditFile.u16(kitBuf(), kitBase(kit) + 12 + 2 * i));
	}

	public void setShirtColor(int kit, int i, Color c) {
		int a = kitBase(kit) + 12 + 2 * i;
		byte[] d = kitBuf();
		EditFile.put16(d, a, toRgb555(c, EditFile.u16(d, a)));
		markKitModified();
	}

	public Color getShortsColor(int kit, int i) {
		return rgb555(EditFile.u16(kitBuf(), kitBase(kit) + 22 + 2 * i));
	}

	public void setShortsColor(int kit, int i, Color c) {
		int a = kitBase(kit) + 22 + 2 * i;
		byte[] d = kitBuf();
		EditFile.put16(d, a, toRgb555(c, EditFile.u16(d, a)));
		markKitModified();
	}

	public int getKitModel(int kit) {
		return EditFile.u16(kitBuf(), kitBase(kit) + 98);
	}

	public int getKitTextureBase() {
		return kitAdr < 0 ? -1 : EditFile.u16(kitBuf(), kitAdr + 2);
	}

	// ---- colours ----
	public static Color rgb555(int v) {
		int r = v & 31, g = (v >> 5) & 31, b = (v >> 10) & 31;
		return new Color(r * 255 / 31, g * 255 / 31, b * 255 / 31);
	}

	/** Keeps bit 15 of the old value (its meaning is unknown). */
	public static int toRgb555(Color c, int old) {
		int r = (c.getRed() * 31 + 127) / 255, g = (c.getGreen() * 31 + 127) / 255,
				b = (c.getBlue() * 31 + 127) / 255;
		return (old & 0x8000) | r | (g << 5) | (b << 10);
	}

	public String toString() {
		return isLibertadores() ? getName() + " [" + special.shortLabel + "]" : getName();
	}
}
