package editor;

/** One used slot of the player table. */
public class Player implements Comparable<Player> {
	public final EditFile file;
	public final int index;
	public final int adr;

	public Player(EditFile file, int index) {
		this.file = file;
		this.index = index;
		this.adr = EditFile.PLAYERS + index * EditFile.PLAYER_SIZE;
	}

	public int getId() {
		return file.s32(adr);
	}

	public String getName() {
		return file.utf8(adr + 50, 46);
	}

	public void setName(String s) {
		file.putUtf8(adr + 50, 46, s);
		file.setModified();
	}

	public String getJapaneseName() {
		return file.utf8(adr + 4, 46);
	}

	public void setJapaneseName(String s) {
		file.putUtf8(adr + 4, 46, s);
		file.setModified();
	}

	public String getShirtName() {
		return file.utf8(adr + 96, 16);
	}

	public void setShirtName(String s) {
		file.putUtf8(adr + 96, 16, s);
		file.setModified();
	}

	public int get(String key) {
		return PlayerFields.get(key).get(file, adr);
	}

	public void set(String key, int v) {
		PlayerFields.get(key).set(file, adr, v);
		file.setModified();
	}

	public int get(Field f) {
		return f.get(file, adr);
	}

	public void set(Field f, int v) {
		f.set(file, adr, v);
		file.setModified();
	}

	public boolean bit(int rel, int bit) {
		return ((file.u8(adr + rel) >> bit) & 1) == 1;
	}

	public void setBit(int rel, int bit, boolean on) {
		int v = file.u8(adr + rel);
		v = on ? (v | (1 << bit)) : (v & ~(1 << bit));
		file.put8(adr + rel, v);
		file.setModified();
	}

	public boolean canPlay(int pos) {
		return bit(PlayerFields.POSITION_BYTE[pos], 7);
	}

	public void setCanPlay(int pos, boolean on) {
		setBit(PlayerFields.POSITION_BYTE[pos], 7, on);
	}

	public String getPositionName() {
		int r = get("regPos");
		return r >= 0 && r < PlayerFields.POSITIONS.length ? PlayerFields.POSITIONS[r] : "?";
	}

	/** Simple overall: average of the 7-bit abilities that matter for the registered position. */
	public int rating() {
		int sum = 0, n = 0;
		for (Field f : PlayerFields.ABILITIES) {
			if (f.max != 99 || f.key.equals("tactAware")) continue;
			if (f.key.equals("gk") && get("regPos") != 0) continue;
			sum += get(f);
			n++;
		}
		return n == 0 ? 0 : sum / n;
	}

	public String toString() {
		return getName();
	}

	public int compareTo(Player o) {
		return getName().compareToIgnoreCase(o.getName());
	}
}
