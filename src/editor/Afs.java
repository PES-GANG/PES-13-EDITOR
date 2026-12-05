package editor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * A PES 2013 .img file (AFS archive), read only: the editor never writes .img files (afs2fs is used instead).
 * Entries are usually compressed with the WESYS variant of zlib. See docs/04 and docs/10.
 */
public class Afs {
	public final File file;
	public final int[] offset, size;

	public Afs(File f) throws IOException {
		file = f;
		RandomAccessFile r = new RandomAccessFile(f, "r");
		try {
			byte[] h = new byte[8];
			r.readFully(h);
			if (h[0] != 'A' || h[1] != 'F' || h[2] != 'S' || h[3] != 0) throw new IOException(f.getName() + " is not an AFS (.img) file.");
			int n = le32(h, 4);
			if (n < 0 || n > 200000) throw new IOException("Bad entry count in " + f.getName());
			byte[] t = new byte[8 * n];
			r.readFully(t);
			offset = new int[n];
			size = new int[n];
			for (int i = 0; i < n; i++) {
				offset[i] = le32(t, 8 * i);
				size[i] = le32(t, 8 * i + 4);
			}
		} finally {
			r.close();
		}
	}

	public int count() {
		return offset.length;
	}

	/** Raw bytes of an entry as stored in the .img (usually WESYS-compressed). */
	public byte[] raw(int i) throws IOException {
		byte[] b = new byte[size[i]];
		if (size[i] == 0) return b;
		RandomAccessFile r = new RandomAccessFile(file, "r");
		try {
			r.seek(offset[i] & 0xFFFFFFFFL);
			r.readFully(b);
		} finally {
			r.close();
		}
		return b;
	}

	// ---- WESYS ----
	/** "?? ?? 0|1 WESYS": entries use 00 01, items inside emblem packs 00 00; the third byte is 1 when compressed. */
	public static boolean isWesys(byte[] b) {
		return b != null && b.length >= 16 && b[0] == 0 && (b[2] == 0 || b[2] == 1) && b[3] == 'W' && b[4] == 'E' && b[5] == 'S'
				&& b[6] == 'Y' && b[7] == 'S';
	}

	/** Packs data the same way as orig: plain when orig was plain, stored or compressed WESYS with its header bytes. */
	public static byte[] repackLike(byte[] orig, byte[] data) {
		if (!isWesys(orig)) return data;
		byte[] o;
		if (orig[2] == 0) {
			o = new byte[16 + data.length];
			System.arraycopy(orig, 0, o, 0, 8);
			put32(o, 8, data.length);
			put32(o, 12, le32(orig, 12) == 0 ? 0 : data.length);
			System.arraycopy(data, 0, o, 16, data.length);
		} else {
			o = pack(data);
			o[1] = orig[1];
		}
		return o;
	}

	/** Uncompressed contents (the data itself when it is not WESYS-compressed). */
	public static byte[] unpack(byte[] b) throws IOException {
		if (!isWesys(b)) return b;
		int cs = le32(b, 8), us = le32(b, 12);
		if (b[2] == 0) { // stored, not compressed
			byte[] o = new byte[Math.min(us > 0 ? us : cs, b.length - 16)];
			System.arraycopy(b, 16, o, 0, o.length);
			return o;
		}
		Inflater inf = new Inflater();
		inf.setInput(b, 16, Math.min(cs, b.length - 16));
		byte[] o = new byte[us];
		try {
			int n = 0;
			while (n < us && !inf.finished()) {
				int k = inf.inflate(o, n, us - n);
				if (k == 0 && (inf.needsInput() || inf.needsDictionary())) break;
				n += k;
			}
		} catch (DataFormatException e) {
			throw new IOException("Damaged WESYS entry: " + e.getMessage());
		} finally {
			inf.end();
		}
		return o;
	}

	/** WESYS-compressed copy, like the game's own entries ("00 01 01 WESYS", sizes, zlib). */
	public static byte[] pack(byte[] data) {
		Deflater d = new Deflater(9);
		d.setInput(data);
		d.finish();
		ByteArrayOutputStream bo = new ByteArrayOutputStream(data.length / 2 + 64);
		byte[] buf = new byte[65536];
		while (!d.finished()) {
			int n = d.deflate(buf);
			bo.write(buf, 0, n);
		}
		d.end();
		byte[] z = bo.toByteArray();
		byte[] o = new byte[16 + z.length];
		o[0] = 0;
		o[1] = 1;
		o[2] = 1;
		o[3] = 'W';
		o[4] = 'E';
		o[5] = 'S';
		o[6] = 'Y';
		o[7] = 'S';
		put32(o, 8, z.length);
		put32(o, 12, data.length);
		System.arraycopy(z, 0, o, 16, z.length);
		return o;
	}

	static int le32(byte[] b, int a) {
		return (b[a] & 0xFF) | ((b[a + 1] & 0xFF) << 8) | ((b[a + 2] & 0xFF) << 16) | ((b[a + 3] & 0xFF) << 24);
	}

	static int le16(byte[] b, int a) {
		return (b[a] & 0xFF) | ((b[a + 1] & 0xFF) << 8);
	}

	static void put32(byte[] b, int a, int v) {
		for (int i = 0; i < 4; i++) b[a + i] = (byte) (v >> (8 * i));
	}

	static void put16(byte[] b, int a, int v) {
		b[a] = (byte) v;
		b[a + 1] = (byte) (v >> 8);
	}
}
