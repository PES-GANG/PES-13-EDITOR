package editor;

/**
 * A bit field inside a player record: (byte offset, shift, bits) of a little-endian word, plus a value offset.
 * value shown = raw + add.
 */
public class Field {
	public final String key;
	public final String label;
	public final int offset;
	public final int shift;
	public final int bits;
	public final int add;
	public final int width; // bytes read (1, 2 or 4)
	public final int min;
	public final int max;
	public final boolean signed4;

	public Field(String key, String label, int offset, int shift, int bits, int add, int min, int max) {
		this(key, label, offset, shift, bits, add, min, max, false);
	}

	public Field(String key, String label, int offset, int shift, int bits, int add, int min, int max, boolean signed4) {
		this.key = key;
		this.label = label;
		this.offset = offset;
		this.shift = shift;
		this.bits = bits;
		this.add = add;
		this.min = min;
		this.max = max;
		this.signed4 = signed4;
		int top = shift + bits;
		this.width = top <= 8 ? 1 : (top <= 16 ? 2 : 4);
	}

	private int mask() {
		return bits == 32 ? -1 : (1 << bits) - 1;
	}

	public int get(EditFile f, int base) {
		return get(f.data, base);
	}

	public int get(byte[] d, int base) {
		int a = base + offset;
		int w;
		if (width == 1) w = EditFile.u8(d, a);
		else if (width == 2) w = EditFile.u16(d, a);
		else w = EditFile.s32(d, a);
		int raw = (w >>> shift) & mask();
		if (signed4 && raw >= 8) raw -= 16;
		return raw + add;
	}

	public void set(EditFile f, int base, int value) {
		set(f.data, base, value);
	}

	public void set(byte[] d, int base, int value) {
		if (value < min) value = min;
		if (value > max) value = max;
		int raw = value - add;
		if (signed4 && raw < 0) raw += 16;
		raw &= mask();
		int a = base + offset;
		if (width == 1) {
			int w = EditFile.u8(d, a);
			w = (w & ~(mask() << shift)) | (raw << shift);
			EditFile.put8(d, a, w);
		} else if (width == 2) {
			int w = EditFile.u16(d, a);
			w = (w & ~(mask() << shift)) | (raw << shift);
			EditFile.put16(d, a, w);
		} else {
			int w = EditFile.s32(d, a);
			w = (w & ~(mask() << shift)) | (raw << shift);
			EditFile.put32(d, a, w);
		}
	}

	public boolean isFlag() {
		return bits == 1 && min == 0 && max == 1;
	}
}
