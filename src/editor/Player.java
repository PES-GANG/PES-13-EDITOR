package editor;

/** One used slot of the player table (in EDIT.bin or in dt04.img #36 for Copa Libertadores). */
public class Player implements Comparable<Player> {
	public final EditFile file;
	public final SpecialTeams special;
	public int index;
	public int adr;

	public Player(EditFile file, int index) {
		this(file, null, index, EditFile.PLAYERS + index * EditFile.PLAYER_SIZE);
	}

	public Player(EditFile file, SpecialTeams special, int index, int adr) {
		this.file = file;
		this.special = special;
		this.index = index;
		this.adr = adr;
	}

	public boolean isLibertadores() {
		return special != null;
	}

	public byte[] buf() {
		return special != null ? special.players : file.data;
	}

	public void markModified() {
		if (special != null) special.markPlayersModified();
		else if (file != null) file.setModified();
	}

	public int getId() {
		return EditFile.s32(buf(), adr);
	}

	/** Callname ID (offset 112, u32; matches player ID for default players, doc 29). */
	public int getCallnameId() {
		return EditFile.s32(buf(), adr + 112);
	}

	public void setCallnameId(int id) {
		EditFile.put32(buf(), adr + 112, Math.max(0, id));
		markModified();
	}

	public String getName() {
		return EditFile.utf8(buf(), adr + 50, 46);
	}

	public void setName(String s) {
		EditFile.putUtf8(buf(), adr + 50, 46, s);
		markModified();
	}

	public String getJapaneseName() {
		return EditFile.utf8(buf(), adr + 4, 46);
	}

	public void setJapaneseName(String s) {
		EditFile.putUtf8(buf(), adr + 4, 46, s);
		markModified();
	}

	public String getShirtName() {
		return EditFile.utf8(buf(), adr + 96, 16);
	}

	public void setShirtName(String s) {
		EditFile.putUtf8(buf(), adr + 96, 16, s);
		markModified();
	}

	public int get(String key) {
		return PlayerFields.get(key).get(buf(), adr);
	}

	public void set(String key, int v) {
		PlayerFields.get(key).set(buf(), adr, v);
		markModified();
	}

	public int get(Field f) {
		return f.get(buf(), adr);
	}

	public void set(Field f, int v) {
		f.set(buf(), adr, v);
		markModified();
	}

	public boolean bit(int rel, int bit) {
		return ((EditFile.u8(buf(), adr + rel) >> bit) & 1) == 1;
	}

	public void setBit(int rel, int bit, boolean on) {
		byte[] d = buf();
		int v = EditFile.u8(d, adr + rel);
		v = on ? (v | (1 << bit)) : (v & ~(1 << bit));
		EditFile.put8(d, adr + rel, v);
		markModified();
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
