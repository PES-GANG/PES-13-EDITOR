package editor;

import java.util.zip.CRC32;

/**
 * Encryption of PES 2013 (PC) save files (EDIT.bin, OPTION.bin, FACExxx.bin...).
 * See docs/01-cifrado-archivos-save.md.
 */
public final class Pes13Crypt {
	public static final byte[] MAGIC = { 0x00, 0x00, 0x73, (byte) 0xF5 };
	public static final int CRC_DATA = 772;
	public static final int CRC_HEAD = 774;
	public static final int DATA = 776;

	private static final int[] TABLE = new int[256];
	static {
		for (int i = 0; i < 256; i++) {
			int c = i << 8;
			for (int k = 0; k < 8; k++) {
				c = ((c & 0x8000) != 0) ? ((c << 1) ^ 0x1021) & 0xFFFF : (c << 1) & 0xFFFF;
			}
			TABLE[i] = c;
		}
	}

	private Pes13Crypt() {
	}

	public static boolean hasMagic(byte[] b) {
		if (b == null || b.length < 1024) return false;
		for (int i = 0; i < 4; i++) {
			if (b[i] != MAGIC[i]) return false;
		}
		return true;
	}

	public static int crc16(byte[] b, int off, int len) {
		int c = 0;
		for (int i = off; i < off + len; i++) {
			c = ((c << 8) ^ TABLE[((c >> 8) ^ b[i]) & 0xFF]) & 0xFFFF;
		}
		return (~c) & 0xFFFF;
	}

	static int u16(byte[] b, int o) {
		return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8);
	}

	static void put16(byte[] b, int o, int v) {
		b[o] = (byte) v;
		b[o + 1] = (byte) (v >> 8);
	}

	static void put32(byte[] b, int o, long v) {
		for (int i = 0; i < 4; i++) b[o + i] = (byte) (v >> (8 * i));
	}

	/** True if the checksums already match the bytes as they are (the file is not encrypted). */
	public static boolean isPlain(byte[] b) {
		return crc16(b, 0, CRC_HEAD) == u16(b, CRC_HEAD)
				&& crc16(b, DATA, b.length - DATA) == u16(b, CRC_DATA);
	}

	private static void xorLcg(byte[] b, int start, int end, int key) {
		for (int i = start; i < end; i++) {
			b[i] ^= (byte) ((key >> ((key >> 16) & 15)) & 0xFF);
			key = key * 1103515245 + 12345;
		}
	}

	/** Decrypts in place. */
	public static void decrypt(byte[] b) {
		int k1 = u16(b, CRC_HEAD);
		xorLcg(b, 4, CRC_HEAD, k1);
		int k2 = k1 ^ u16(b, CRC_DATA);
		xorLcg(b, DATA, b.length, k2);
	}

	/** Returns an encrypted copy; also refreshes the checksums of the plain array. */
	public static byte[] encrypt(byte[] plain) {
		byte[] b = plain.clone();
		put32(b, 784, 0);
		CRC32 crc = new CRC32();
		crc.update(b, DATA, b.length - DATA);
		put32(b, 784, crc.getValue());
		put16(b, CRC_DATA, crc16(b, DATA, b.length - DATA));
		put16(b, CRC_HEAD, crc16(b, 0, CRC_HEAD));
		System.arraycopy(b, 784, plain, 784, 4);
		System.arraycopy(b, CRC_DATA, plain, CRC_DATA, 4);
		int k1 = u16(b, CRC_HEAD);
		int k2 = k1 ^ u16(b, CRC_DATA);
		xorLcg(b, DATA, b.length, k2);
		xorLcg(b, 4, CRC_HEAD, k1);
		return b;
	}
}
