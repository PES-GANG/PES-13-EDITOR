package editor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * A PES 2013 .img file (AFS archive). By default the editor uses kitserver afs2fs to leave .img files
 * untouched; writeEntry/restoreEntry also allow direct AFS replacement with a per-entry backup when
 * the user chooses to save without kitserver. Entries are usually WESYS-compressed. See docs/04 and docs/15.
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

	/** Bytes available in-place for entry before the next non-empty entry (or EOF if last entry). */
	public long availableInPlace(int entry) {
		if (entry < 0 || entry >= offset.length) return 0;
		long curOff = offset[entry] & 0xFFFFFFFFL;
		if (curOff == 0) return 0;
		long nextOff = file.length();
		for (int i = 0; i < offset.length; i++) {
			if (i == entry || size[i] == 0) continue;
			long o = offset[i] & 0xFFFFFFFFL;
			if (o > curOff && o < nextOff) nextOff = o;
		}
		return Math.max(0L, nextOff - curOff);
	}

	/** WESYS-compressed copy using 00 00 01 WESYS header (for sub-items inside emblem packs #77 / #2739). */
	public static byte[] packSubItem(byte[] data) {
		byte[] p = packNoPad(data);
		p[1] = 0;
		return p;
	}

	private static byte[] packNoPad(byte[] data) {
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

	/**
	 * Replaces an entry directly inside the .img (AFS sectors aligned to 2048 bytes).
	 * Saves a backup of the original table row (offset, size) + bytes once into backupDir/<entry>.bin.
	 * Writes in-place if it fits before the next entry; refuses to grow dt0f.img past its original size
	 * (PES 2013 1.04 rejects dt0f.img if appended past EOF).
	 */
	public void writeEntry(int entry, byte[] payload, File backupDir) throws IOException {
		if (entry < 0 || entry >= offset.length) throw new IOException("Entry " + entry + " out of range in " + file.getName());
		if (backupDir != null) {
			backupDir.mkdirs();
			File bak = new File(backupDir, entry + ".bin");
			if (!bak.exists()) {
				byte[] orig = raw(entry);
				byte[] out = new byte[8 + orig.length];
				put32(out, 0, offset[entry]);
				put32(out, 4, size[entry]);
				System.arraycopy(orig, 0, out, 8, orig.length);
				java.nio.file.Files.write(bak.toPath(), out);
			}
		}
		RandomAccessFile r = new RandomAccessFile(file, "rw");
		try {
			long fileLen = r.length();
			long curOff = offset[entry] & 0xFFFFFFFFL;
			long nextOff = fileLen;
			if (curOff > 0) {
				for (int i = 0; i < offset.length; i++) {
					if (i == entry || size[i] == 0) continue;
					long o = offset[i] & 0xFFFFFFFFL;
					if (o > curOff && o < nextOff) nextOff = o;
				}
			}
			long avail = curOff > 0 ? (nextOff - curOff) : 0;
			long targetOff;
			if (curOff > 0 && payload.length <= avail) {
				targetOff = curOff;
			} else {
				if (file.getName().equalsIgnoreCase("dt0f.img")) {
					throw new IOException("Entry #" + entry + " (" + payload.length + " B) exceeds its in-place slot ("
							+ avail + " B) in dt0f.img; growing dt0f.img causes PES 2013 to reject the Data Pack.");
				}
				targetOff = ((fileLen + 2047L) / 2048L) * 2048L;
			}
			r.seek(targetOff);
			r.write(payload);
			int padLen = (int) ((((long) payload.length + 2047L) / 2048L) * 2048L - payload.length);
			if (targetOff == curOff) {
				long clearEnd = Math.min(avail, Math.max(size[entry] & 0xFFFFFFFFL, payload.length + padLen));
				int extra = (int) (clearEnd - payload.length);
				if (extra > 0) r.write(new byte[extra]);
			} else if (padLen > 0) {
				r.write(new byte[padLen]);
			}
			byte[] row = new byte[8];
			put32(row, 0, (int) targetOff);
			put32(row, 4, payload.length);
			r.seek(8L + 8L * entry);
			r.write(row);
			offset[entry] = (int) targetOff;
			size[entry] = payload.length;
		} finally {
			r.close();
		}
	}

	/** Restores an entry from backupDir/<entry>.bin and deletes the backup file. Returns true if restored. */
	public boolean restoreEntry(int entry, File backupDir) throws IOException {
		if (backupDir == null) return false;
		File bak = new File(backupDir, entry + ".bin");
		if (!bak.isFile()) return false;
		byte[] b = java.nio.file.Files.readAllBytes(bak.toPath());
		if (b.length < 8) throw new IOException("Invalid backup file: " + bak.getPath());
		int origOff = le32(b, 0);
		int origSize = le32(b, 4);
		if (b.length != 8 + origSize) throw new IOException("Damaged backup file: " + bak.getPath());
		RandomAccessFile r = new RandomAccessFile(file, "rw");
		try {
			if (origSize > 0) {
				r.seek(origOff & 0xFFFFFFFFL);
				r.write(b, 8, origSize);
				int pad = (int) ((((long) origSize + 2047L) / 2048L) * 2048L - origSize);
				if (pad > 0 && (origOff & 0xFFFFFFFFL) + origSize + pad <= r.length()) {
					r.write(new byte[pad]);
				}
			}
			byte[] row = new byte[8];
			put32(row, 0, origOff);
			put32(row, 4, origSize);
			r.seek(8L + 8L * entry);
			r.write(row);
			offset[entry] = origOff;
			size[entry] = origSize;
		} finally {
			r.close();
		}
		bak.delete();
		return true;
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
		int len = ((16 + z.length + 15) / 16) * 16;
		byte[] o = new byte[len];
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
