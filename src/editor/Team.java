package editor;

import java.awt.Color;

/** A team: squad record plus (when present) its name, kit and tactics records, all matched by team id. */
public class Team {
	public static final String[] LANG_NAMES = { "Lang 0", "Lang 1", "Lang 2", "Lang 3", "Lang 4", "Japanese",
			"Lang 6", "Lang 7", "Lang 8", "Lang 9", "Lang 10", "Lang 11", "Russian", "Greek", "Lang 14", "Lang 15",
			"Lang 16", "Lang 17", "Lang 18", "Lang 19" };
	public static final String[] KIT_NAMES = { "Goalkeeper", "Home", "Away" };

	public final EditFile file;
	public final int id;
	public final int squadAdr;
	public final int nameAdr;
	public final int kitAdr;
	public final int tacticsAdr;

	public Team(EditFile file, int id, int squadAdr, int nameAdr, int kitAdr, int tacticsAdr) {
		this.file = file;
		this.id = id;
		this.squadAdr = squadAdr;
		this.nameAdr = nameAdr;
		this.kitAdr = kitAdr;
		this.tacticsAdr = tacticsAdr;
	}

	// ---- names ----
	public String getName() {
		if (nameAdr < 0) return "Team " + id;
		String s = getName(0);
		return s.isEmpty() ? "Team " + id : s;
	}

	public String getName(int lang) {
		if (nameAdr < 0) return "";
		return file.utf8(nameAdr + lang * EditFile.NAME_LEN, EditFile.NAME_LEN);
	}

	public void setName(int lang, String s) {
		if (nameAdr < 0) return;
		file.putUtf8(nameAdr + lang * EditFile.NAME_LEN, EditFile.NAME_LEN, s);
		file.setModified();
	}

	/** Sets every language that uses Latin letters (all but Japanese, Russian and Greek). */
	public void setLatinNames(String s) {
		for (int i = 0; i < EditFile.LANGS; i++) {
			if (i == 5 || i == 12 || i == 13) continue;
			setName(i, s);
		}
	}

	public String getShortName() {
		return nameAdr < 0 ? "" : file.utf8(nameAdr + 1440, 4);
	}

	public void setShortName(String s) {
		if (nameAdr < 0) return;
		file.putUtf8(nameAdr + 1440, 4, s);
		file.setModified();
	}

	public Color getSupporterColor(int i) {
		return nameAdr < 0 ? Color.GRAY : rgb555(file.u16(nameAdr + 1448 + 2 * i));
	}

	public void setSupporterColor(int i, Color c) {
		if (nameAdr < 0) return;
		file.put16(nameAdr + 1448 + 2 * i, toRgb555(c, file.u16(nameAdr + 1448 + 2 * i)));
		file.setModified();
	}

	// ---- squad ----
	public int playerId(int slot) {
		return file.s32(squadAdr + 4 + 4 * slot);
	}

	public int number(int slot) {
		return file.u8(squadAdr + 132 + slot);
	}

	public void setNumber(int slot, int n) {
		file.put8(squadAdr + 132 + slot, n);
		file.setModified();
	}

	public int size() {
		int n = 0;
		for (int i = 0; i < EditFile.SQUAD_MAX; i++) {
			if (playerId(i) != 0) n++;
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
		return pid == 0 ? null : file.playerById.get(pid);
	}

	/** Adds at the first empty slot with the lowest free shirt number; returns the slot or -1 if full. */
	public int add(Player p) {
		if (indexOf(p.getId()) >= 0) return indexOf(p.getId());
		for (int i = 0; i < EditFile.SQUAD_MAX; i++) {
			if (playerId(i) == 0) {
				file.put32(squadAdr + 4 + 4 * i, p.getId());
				setNumber(i, freeNumber());
				file.setModified();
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
		for (int i = s; i < EditFile.SQUAD_MAX - 1; i++) {
			file.put32(squadAdr + 4 + 4 * i, playerId(i + 1));
			file.put8(squadAdr + 132 + i, number(i + 1));
		}
		file.put32(squadAdr + 4 + 4 * (EditFile.SQUAD_MAX - 1), 0);
		file.put8(squadAdr + 132 + EditFile.SQUAD_MAX - 1, 0);
		file.setModified();
		return true;
	}

	/** Puts another player in the same slot (keeps the shirt number). */
	public void replace(int slot, Player p) {
		file.put32(squadAdr + 4 + 4 * slot, p.getId());
		file.setModified();
	}

	public void swapSlots(int a, int b) {
		int ia = playerId(a), ib = playerId(b);
		int na = number(a), nb = number(b);
		file.put32(squadAdr + 4 + 4 * a, ib);
		file.put32(squadAdr + 4 + 4 * b, ia);
		file.put8(squadAdr + 132 + a, nb);
		file.put8(squadAdr + 132 + b, na);
		file.setModified();
	}

	// ---- kits ----
	public boolean hasKits() {
		return kitAdr >= 0;
	}

	private int kitBase(int kit) {
		return kitAdr + 4 + kit * 104;
	}

	public Color getShirtColor(int kit, int i) {
		return rgb555(file.u16(kitBase(kit) + 12 + 2 * i));
	}

	public void setShirtColor(int kit, int i, Color c) {
		int a = kitBase(kit) + 12 + 2 * i;
		file.put16(a, toRgb555(c, file.u16(a)));
		file.setModified();
	}

	public Color getShortsColor(int kit, int i) {
		return rgb555(file.u16(kitBase(kit) + 22 + 2 * i));
	}

	public void setShortsColor(int kit, int i, Color c) {
		int a = kitBase(kit) + 22 + 2 * i;
		file.put16(a, toRgb555(c, file.u16(a)));
		file.setModified();
	}

	public int getKitModel(int kit) {
		return file.u16(kitBase(kit) + 98);
	}

	public int getKitTextureBase() {
		return kitAdr < 0 ? -1 : file.u16(kitAdr + 2);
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
		return getName();
	}
}
