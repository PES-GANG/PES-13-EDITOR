package editor;

import java.awt.image.BufferedImage;

/**
 * Edited emblems inside EDIT.bin (the ones option files use to license teams). See docs/13.
 * <pre>
 * 50 slots of 128 x 128 pixels from byte 5,381,596, 49,152 bytes each, rows top to bottom.
 * Pixel = 3 bytes, big-endian 24 bits: R (6 bits) G (6) B (6) A (6).
 * Team names record, u16 at 1446: 0x8000 | slot = the team uses that edited emblem;
 * otherwise a team id = the team uses the game's emblem of that team (normally its own id).
 * </pre>
 */
public class EditEmblems {
	public static final int START = 5381596, SIZE = 128, BYTES = SIZE * SIZE * 3, SLOTS = 50;
	public static final int FLAG = 0x8000;

	private final EditFile f;

	public EditEmblems(EditFile f) {
		this.f = f;
	}

	public static int adr(int slot) {
		return START + slot * BYTES;
	}

	// ---- team reference ----
	public int ref(Team t) {
		return t.nameAdr < 0 ? t.id : EditFile.u16(t.nameBuf(), t.nameAdr + 1446);
	}

	/** Edited emblem slot of a team, or -1 when it uses a game emblem. */
	public int slotOf(Team t) {
		if (t.isLibertadores()) return -1;
		int r = ref(t);
		return r != 0xFFFF && (r & FLAG) != 0 && (r & 0x7FFF) < SLOTS ? r & 0x7FFF : -1;
	}

	/** Team whose game emblem this team shows (its own id, or another team's), or -1 when it uses an edited one. */
	public int gameEmblemOf(Team t) {
		int r = ref(t);
		if (r == 0xFFFF || r == 0) return t.id;
		if (!t.isLibertadores() && (r & FLAG) != 0) return (r & 0x7FFF) < SLOTS ? -1 : t.id;
		return r;
	}

	public void setRef(Team t, int v) {
		if (t.nameAdr < 0) return;
		EditFile.put16(t.nameBuf(), t.nameAdr + 1446, v);
		t.markNameModified();
	}

	// ---- pixels ----
	public BufferedImage image(int slot) {
		BufferedImage im = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		int a = adr(slot);
		for (int y = 0; y < SIZE; y++)
			for (int x = 0; x < SIZE; x++) {
				int p = a + (y * SIZE + x) * 3;
				int v = ((f.data[p] & 0xFF) << 16) | ((f.data[p + 1] & 0xFF) << 8) | (f.data[p + 2] & 0xFF);
				int r = (v >> 18) & 63, g = (v >> 12) & 63, b = (v >> 6) & 63, al = v & 63;
				im.setRGB(x, y, (c8(al) << 24) | (c8(r) << 16) | (c8(g) << 8) | c8(b));
			}
		return im;
	}

	private static int c8(int v6) {
		return (v6 << 2) | (v6 >> 4);
	}

	private static int c6(int v8) {
		return (v8 * 63 + 127) / 255;
	}

	public void setImage(int slot, BufferedImage src) {
		BufferedImage im = WeImage.scaled(src, SIZE, SIZE);
		int a = adr(slot);
		for (int y = 0; y < SIZE; y++)
			for (int x = 0; x < SIZE; x++) {
				int c = im.getRGB(x, y);
				int al = c6(c >>> 24);
				int v = al == 0 ? 0 : (c6((c >> 16) & 255) << 18) | (c6((c >> 8) & 255) << 12) | (c6(c & 255) << 6) | al;
				int p = a + (y * SIZE + x) * 3;
				f.data[p] = (byte) (v >> 16);
				f.data[p + 1] = (byte) (v >> 8);
				f.data[p + 2] = (byte) v;
			}
		f.setModified();
	}

	public void clear(int slot) {
		java.util.Arrays.fill(f.data, adr(slot), adr(slot) + BYTES, (byte) 0);
		f.setModified();
	}

	public boolean isEmpty(int slot) {
		int a = adr(slot);
		for (int i = 0; i < BYTES; i++) {
			if (f.data[a + i] != 0) return false;
		}
		return true;
	}

	/** Teams using a slot. */
	public java.util.List<Team> users(int slot) {
		java.util.List<Team> r = new java.util.ArrayList<Team>();
		for (Team t : f.teams) {
			if (slotOf(t) == slot) r.add(t);
		}
		return r;
	}

	/** A slot no team uses and with no picture, or -1. */
	public int freeSlot() {
		for (int s = 0; s < SLOTS; s++) {
			if (users(s).isEmpty() && isEmpty(s)) return s;
		}
		for (int s = 0; s < SLOTS; s++) {
			if (users(s).isEmpty()) return s;
		}
		return -1;
	}

	/**
	 * Gives the team an edited emblem from an image: its own slot when it has one, otherwise a free slot
	 * (the team then points to it). Returns the slot.
	 */
	public int importFor(Team t, BufferedImage im) {
		int s = slotOf(t);
		if (s < 0 || users(s).size() > 1) {
			s = freeSlot();
			if (s < 0) return -1;
		}
		setImage(s, im);
		setRef(t, FLAG | s);
		return s;
	}

	/** The team goes back to its own game emblem; the slot is cleared when nobody else uses it. */
	public void removeFrom(Team t) {
		int s = slotOf(t);
		setRef(t, t.id);
		if (s >= 0 && users(s).isEmpty()) clear(s);
	}

	public int usedSlots() {
		int n = 0;
		for (int s = 0; s < SLOTS; s++) {
			if (!users(s).isEmpty()) n++;
		}
		return n;
	}
}
