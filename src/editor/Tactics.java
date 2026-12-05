package editor;

/**
 * The formation and tactics of a team (EDIT.bin tactics record, 2756 bytes). See docs/03.
 * The record keeps four formation blocks (196 bytes each, from byte 1628). In the original game they are
 * identical; in patches block 0 holds the current formation and the other three may differ, so the
 * editor works on one block at a time (setCopy) and copyToOtherCopies() makes them equal on request.
 */
public class Tactics {
	public static final int SET_PIECES = 1620;
	public static final String[] SET_PIECE_NAMES = { "Long free kicks", "Short free kicks", "Left corners",
			"Right corners", "Penalties", "2nd free kick taker", "Captain" };
	public static final int BLOCK = 1628, BLOCK_SIZE = 196, BLOCKS = 4;
	/** Offsets inside a block. */
	public static final int POS = 4, ROLE = 24, ARROWS = 35, EMPHASIS = 46, MARK = 79, SLIDERS = 180;
	public static final String[] SLIDER_NAMES = { "Player support", "Support range", "Position switch", "Pressure",
			"Defensive line", "Compactness", "Defensive strategy" };
	/** Arrow bits, clockwise from "back" (as seen with the team attacking upwards). */
	public static final String[] ARROW_NAMES = { "Back", "Back-right", "Right", "Forward-right", "Forward",
			"Forward-left", "Left", "Back-left" };
	public static final String[] EMPHASIS_NAMES = { "Defensive", "Balanced", "Attacking" };

	/** x across the pitch (0 = left touchline, 100 = right) and depth (0 = own goal line, ~50 = halfway). */
	public static final int WIDTH = 100, DEPTH = 50;

	public final Team team;
	private final EditFile f;
	private final int adr;
	private int copy;

	public Tactics(Team t) {
		team = t;
		f = t.file;
		adr = t.tacticsAdr;
	}

	public boolean exists() {
		return adr >= 0;
	}

	private int b(int k) {
		return adr + BLOCK + k * BLOCK_SIZE;
	}

	/** Which of the four formation blocks is read and written (0 = the one in use). */
	public void setCopy(int k) {
		copy = Math.max(0, Math.min(BLOCKS - 1, k));
	}

	public int getCopy() {
		return copy;
	}

	/** True when the first 90 bytes (formation) and the sliders of the four blocks are equal. */
	public boolean copiesEqual() {
		for (int k = 1; k < BLOCKS; k++) {
			for (int i = 0; i < 90; i++) {
				if (f.data[b(0) + i] != f.data[b(k) + i]) return false;
			}
			for (int i = SLIDERS; i < SLIDERS + 7; i++) {
				if (f.data[b(0) + i] != f.data[b(k) + i]) return false;
			}
		}
		return true;
	}

	/** Copies the formation part of the current block to the other three. */
	public void copyToOtherCopies() {
		for (int k = 0; k < BLOCKS; k++) {
			if (k == copy) continue;
			System.arraycopy(f.data, b(copy) + POS, f.data, b(k) + POS, MARK + 11 - POS);
			System.arraycopy(f.data, b(copy) + SLIDERS, f.data, b(k) + SLIDERS, 7);
		}
		f.setModified();
	}

	private void putAll(int rel, int v) {
		f.put8(b(copy) + rel, v);
		f.setModified();
	}

	// ---- positions (index 1..10; 0 is the goalkeeper, always at the goal) ----
	public int depth(int i) {
		return i == 0 ? 0 : f.u8(b(copy) + POS + 2 * (i - 1));
	}

	public int across(int i) {
		return i == 0 ? WIDTH / 2 : f.u8(b(copy) + POS + 2 * (i - 1) + 1);
	}

	public void setPosition(int i, int depth, int across) {
		if (i == 0) return;
		depth = Math.max(2, Math.min(DEPTH - 2, depth));
		across = Math.max(2, Math.min(WIDTH - 2, across));
		putAll(POS + 2 * (i - 1), depth);
		putAll(POS + 2 * (i - 1) + 1, across);
	}

	public int role(int i) {
		return f.u8(b(copy) + ROLE + i);
	}

	public void setRole(int i, int code) {
		putAll(ROLE + i, code);
	}

	/** Position (0 GK .. 13 CF, as in PlayerFields.POSITIONS) of a role code. */
	public static int positionOf(int role) {
		if (role == 0) return 0;
		if (role == 4) return 1; // CWP (sweeper)
		if (role >= 1 && role <= 7) return 2;
		if (role == 8) return 3;
		if (role == 9) return 4;
		if (role <= 14) return 5;
		if (role <= 21) return 6;
		if (role == 22) return 7;
		if (role == 23) return 8;
		if (role <= 28) return 9;
		if (role == 29) return 10;
		if (role == 30) return 11;
		if (role <= 35) return 12;
		return 13;
	}

	/**
	 * Role code for a position at a place across the pitch. Central positions have three lanes
	 * (left, centre, right); codes seen in the game's own data.
	 */
	public static int roleFor(int pos, int across) {
		int lane = across < 45 ? 0 : across <= 58 ? 1 : 2;
		switch (pos) {
		case 0:
			return 0;
		case 1:
			return 4;
		case 2:
			return lane == 0 ? 1 : lane == 1 ? 3 : 7;
		case 3:
			return 8;
		case 4:
			return 9;
		case 5:
			return 10 + 2 * lane;
		case 6:
			return 17 + 2 * lane;
		case 7:
			return 22;
		case 8:
			return 23;
		case 9:
			return 24 + 2 * lane;
		case 10:
			return 29;
		case 11:
			return 30;
		case 12:
			return 31 + 2 * lane;
		default:
			return 36 + 2 * lane;
		}
	}

	public int position(int i) {
		return positionOf(role(i));
	}

	/**
	 * Changes the position name. A code already in that position's group is kept (patches use the
	 * in-between codes too); otherwise the lane (left/centre/right) comes from the place on the pitch.
	 */
	public void setPosition(int i, int pos) {
		if (i == 0 || position(i) == pos) return;
		setRole(i, roleFor(pos, across(i)));
	}

	private static boolean isLaneCode(int r) {
		int[] lanes = { 1, 3, 7, 10, 12, 14, 17, 19, 21, 24, 26, 28, 31, 33, 35, 36, 38, 40 };
		for (int l : lanes) {
			if (l == r) return true;
		}
		return false;
	}

	/** After dragging a player: same position, maybe another lane (only for the game's own lane codes). */
	public void updateLane(int i) {
		if (i == 0 || !isLaneCode(role(i))) return;
		int r = roleFor(position(i), across(i));
		if (r != role(i) && isLaneCode(r)) setRole(i, r);
	}

	// ---- per player ----
	public int arrows(int i) {
		return f.u8(b(copy) + ARROWS + i);
	}

	public void setArrows(int i, int v) {
		putAll(ARROWS + i, v);
	}

	public int emphasis(int i) {
		return f.u8(b(copy) + EMPHASIS + i);
	}

	public void setEmphasis(int i, int v) {
		putAll(EMPHASIS + i, v);
	}

	/** Marking target (another formation index), or 255 for none. */
	public int marking(int i) {
		return f.u8(b(copy) + MARK + i);
	}

	public void setMarking(int i, int v) {
		putAll(MARK + i, v);
	}

	// ---- team ----
	public int slider(int s) {
		return f.u8(b(copy) + SLIDERS + s);
	}

	public void setSlider(int s, int v) {
		putAll(SLIDERS + s, Math.max(0, Math.min(100, v)));
	}

	/** Squad slot (0-based) of a set-piece taker or the captain. */
	public int setPiece(int k) {
		return f.u8(adr + SET_PIECES + k);
	}

	public void setSetPiece(int k, int slot) {
		f.put8(adr + SET_PIECES + k, slot);
		f.setModified();
	}

	/** Copies the formation part (positions, roles, arrows, emphasis, marking, sliders) of another team's block in use. */
	public void copyFormation(Tactics o) {
		System.arraycopy(o.f.data, o.b(o.copy) + POS, f.data, b(copy) + POS, MARK + 11 - POS);
		System.arraycopy(o.f.data, o.b(o.copy) + SLIDERS, f.data, b(copy) + SLIDERS, 7);
		f.setModified();
	}

	/** "4-4-2" style name, from the number of players in each line. */
	public String shape() {
		int[] lines = new int[5];
		for (int i = 1; i <= 10; i++) {
			int p = position(i);
			int l = p <= 4 ? 0 : p == 5 ? 1 : p <= 8 ? 2 : p == 9 ? 3 : 4;
			lines[l]++;
		}
		StringBuilder sb = new StringBuilder();
		for (int n : lines) {
			if (n == 0) continue;
			if (sb.length() > 0) sb.append('-');
			sb.append(n);
		}
		return sb.toString();
	}
}
