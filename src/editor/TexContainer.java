package editor;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The contents of an .img entry once uncompressed: a small container with a table of items.
 * <pre>
 * u32 count, u32 8 (table offset), then count x { u32 offset, u32 size, s32 name offset (-16 = no name) }
 * </pre>
 * Items are WE00 textures, models (.obj) and others; names (e.g. "ball_000.tex") are zero-ended strings at the end.
 */
public class TexContainer {
	public byte[] data;
	public final List<int[]> items = new ArrayList<int[]>(); // {offset, size, nameOffset}

	/** Returns null when the data is not such a container. */
	public static TexContainer parse(byte[] d) {
		if (d == null || d.length < 20) return null;
		int n = Afs.le32(d, 0), tab = Afs.le32(d, 4);
		if (tab != 8 || n <= 0 || n > 4096 || 8 + 12L * n > d.length) return null;
		TexContainer c = new TexContainer();
		c.data = d;
		int nonEmpty = 0;
		for (int k = 0; k < n; k++) {
			int o = Afs.le32(d, 8 + 12 * k), s = Afs.le32(d, 12 + 12 * k), nm = Afs.le32(d, 16 + 12 * k);
			if (s < 0 || (s > 0 && o <= 0) || o < 0 || (long) o + s > d.length) return null;
			if (o > 0) nonEmpty++;
			c.items.add(new int[] { o, s, nm });
		}
		return nonEmpty > 0 ? c : null;
	}

	public int count() {
		return items.size();
	}

	public String name(int k) {
		int p = items.get(k)[2];
		if (p <= 0 || p >= data.length) return "";
		int e = p;
		while (e < data.length && data[e] != 0 && e - p < 120) e++;
		return new String(data, p, e - p, StandardCharsets.ISO_8859_1);
	}

	public byte[] item(int k) {
		int[] it = items.get(k);
		byte[] b = new byte[it[1]];
		System.arraycopy(data, it[0], b, 0, it[1]);
		return b;
	}

	/**
	 * Replaces an item. With the same size the bytes are swapped in place; otherwise the item is
	 * resized and every offset after it (items and names) moves by the difference, keeping 16-byte alignment.
	 */
	public void replace(int k, byte[] nb) {
		int[] it = items.get(k);
		if (nb.length == it[1]) {
			System.arraycopy(nb, 0, data, it[0], nb.length);
			return;
		}
		int oldEnd = it[0] + it[1];
		int delta = (nb.length - it[1] + 15) & ~15; // multiple of 16, so what follows keeps its alignment
		byte[] out = new byte[data.length + delta];
		System.arraycopy(data, 0, out, 0, it[0]);
		System.arraycopy(nb, 0, out, it[0], nb.length);
		System.arraycopy(data, oldEnd, out, oldEnd + delta, data.length - oldEnd);
		for (int j = 0; j < items.size(); j++) {
			int[] x = items.get(j);
			if (j == k) x[1] = nb.length;
			else if (x[0] >= oldEnd) x[0] += delta;
			if (x[2] > 0 && x[2] >= oldEnd) x[2] += delta;
			Afs.put32(out, 8 + 12 * j, x[0]);
			Afs.put32(out, 12 + 12 * j, x[1]);
			Afs.put32(out, 16 + 12 * j, x[2]);
		}
		data = out;
	}

	/** The item uncompressed (items of emblem packs are WESYS-compressed one by one). */
	public byte[] texture(int k) {
		byte[] b = item(k);
		try {
			return Afs.unpack(b);
		} catch (java.io.IOException e) {
			return b;
		}
	}

	/** Replaces an item with a texture, compressed the same way as the item it replaces. */
	public void setTexture(int k, byte[] we) {
		replace(k, Afs.repackLike(item(k), we));
	}

	public int find(String name) {
		for (int k = 0; k < items.size(); k++) {
			if (name.equalsIgnoreCase(name(k))) return k;
		}
		return -1;
	}

	/**
	 * Adds a named item at the end. The container is rebuilt: table, items (16-byte aligned) and the
	 * names at the end, the same layout the game's packs use.
	 */
	public int add(String name, byte[] item) {
		int n = items.size() + 1;
		List<byte[]> datas = new ArrayList<byte[]>();
		List<String> names = new ArrayList<String>();
		for (int k = 0; k < items.size(); k++) {
			datas.add(item(k));
			names.add(items.get(k)[2] > 0 ? name(k) : null);
		}
		datas.add(item);
		names.add(name);
		int p = (8 + 12 * n + 15) & ~15;
		int[] off = new int[n];
		for (int k = 0; k < n; k++) {
			if (k < items.size() && items.get(k)[0] == 0 && datas.get(k).length == 0) {
				off[k] = 0;
				continue;
			}
			off[k] = p;
			p = (p + datas.get(k).length + 15) & ~15;
		}
		int namesAt = p;
		int[] noff = new int[n];
		java.io.ByteArrayOutputStream nb = new java.io.ByteArrayOutputStream();
		for (int k = 0; k < n; k++) {
			if (names.get(k) == null) {
				noff[k] = k < items.size() ? items.get(k)[2] : -16;
				continue;
			}
			noff[k] = namesAt + nb.size();
			byte[] t = names.get(k).getBytes(StandardCharsets.ISO_8859_1);
			nb.write(t, 0, t.length);
			nb.write(0);
		}
		byte[] out = new byte[(namesAt + nb.size() + 15) & ~15];
		Afs.put32(out, 0, n);
		Afs.put32(out, 4, 8);
		items.clear();
		for (int k = 0; k < n; k++) {
			Afs.put32(out, 8 + 12 * k, off[k]);
			Afs.put32(out, 12 + 12 * k, datas.get(k).length);
			Afs.put32(out, 16 + 12 * k, noff[k]);
			System.arraycopy(datas.get(k), 0, out, off[k], datas.get(k).length);
			items.add(new int[] { off[k], datas.get(k).length, noff[k] });
		}
		byte[] na = nb.toByteArray();
		System.arraycopy(na, 0, out, namesAt, na.length);
		data = out;
		return n - 1;
	}

	/**
	 * Rebuilds the container using Konami's compact 4-byte alignment (table at 8, items 4-byte aligned,
	 * names 4-byte zero-padded; see docs/11), optionally recompressing WESYS sub-items at zlib level 9 so
	 * modified emblem packs (#2739 in dt0f.img, #77 in dt04.img) always fit inside their original AFS slot.
	 */
	public void compact(boolean recompressItems) {
		int n = items.size();
		List<byte[]> datas = new ArrayList<byte[]>(n);
		List<String> names = new ArrayList<String[]>(n) != null ? new ArrayList<String>(n) : null;
		int[] origNoff = new int[n];
		for (int k = 0; k < n; k++) {
			int[] meta = items.get(k);
			origNoff[k] = meta[2];
			names.add(meta[2] > 0 ? name(k) : null);
			if (meta[0] == 0 || meta[1] == 0) {
				datas.add(new byte[0]);
				continue;
			}
			byte[] it = item(k);
			if (recompressItems && Afs.isWesys(it) && it[2] == 1) {
				try {
					byte[] u = Afs.unpack(it);
					byte[] z9 = Afs.packSubItem(u);
					z9[1] = it[1];
					if (z9.length < it.length) it = z9;
				} catch (Exception e) {
					// keep original item
				}
			}
			datas.add(it);
		}
		int p = (8 + 12 * n + 3) & ~3;
		int[] off = new int[n];
		for (int k = 0; k < n; k++) {
			if (datas.get(k).length == 0 && items.get(k)[0] == 0) {
				off[k] = 0;
			} else {
				off[k] = p;
				p = (p + datas.get(k).length + 3) & ~3;
			}
		}
		int namesAt = p;
		int[] noff = new int[n];
		java.io.ByteArrayOutputStream nb = new java.io.ByteArrayOutputStream();
		for (int k = 0; k < n; k++) {
			String nm = names.get(k);
			if (nm == null) {
				noff[k] = origNoff[k];
			} else {
				noff[k] = namesAt + nb.size();
				byte[] t = nm.getBytes(StandardCharsets.ISO_8859_1);
				nb.write(t, 0, t.length);
				nb.write(0);
				while ((nb.size() & 3) != 0) nb.write(0);
			}
		}
		byte[] na = nb.toByteArray();
		byte[] out = new byte[(namesAt + na.length + 3) & ~3];
		Afs.put32(out, 0, n);
		Afs.put32(out, 4, 8);
		items.clear();
		for (int k = 0; k < n; k++) {
			byte[] d = datas.get(k);
			Afs.put32(out, 8 + 12 * k, off[k]);
			Afs.put32(out, 12 + 12 * k, d.length);
			Afs.put32(out, 16 + 12 * k, noff[k]);
			if (d.length > 0) System.arraycopy(d, 0, out, off[k], d.length);
			items.add(new int[] { off[k], d.length, noff[k] });
		}
		System.arraycopy(na, 0, out, namesAt, na.length);
		data = out;
	}
}
