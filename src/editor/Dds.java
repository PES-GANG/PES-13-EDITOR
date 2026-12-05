package editor;

import java.awt.image.BufferedImage;

/**
 * DDS files inside WE00 textures: reads DXT1, DXT3, DXT5 and 32-bit (A8R8G8B8 / X8R8G8B8);
 * writes 32-bit A8R8G8B8 with the same number of mipmaps (bigger than DXT, but no quality loss).
 */
public class Dds {
	private static final int DDSD_CAPS = 0x1, DDSD_HEIGHT = 0x2, DDSD_WIDTH = 0x4, DDSD_PITCH = 0x8, DDSD_PIXELFORMAT = 0x1000,
			DDSD_MIPMAPCOUNT = 0x20000;

	static int fourCC(byte[] b, int at) {
		return Afs.le32(b, at + 84);
	}

	static String formatName(byte[] b, int at) {
		int pfFlags = Afs.le32(b, at + 80);
		if ((pfFlags & 4) != 0) {
			int fc = fourCC(b, at);
			return new String(new char[] { (char) (fc & 0xFF), (char) ((fc >> 8) & 0xFF), (char) ((fc >> 16) & 0xFF), (char) ((fc >> 24) & 0xFF) });
		}
		return Afs.le32(b, at + 88) + "-bit";
	}

	static int mipCount(byte[] b, int at) {
		int flags = Afs.le32(b, at + 8);
		return (flags & DDSD_MIPMAPCOUNT) != 0 ? Math.max(1, Afs.le32(b, at + 28)) : 1;
	}

	/** First mip level of a DDS at b[at..], or null when the format is not supported. */
	static BufferedImage decode(byte[] b, int at) {
		if (b.length < at + 128 || b[at] != 'D' || b[at + 1] != 'D' || b[at + 2] != 'S') return null;
		int h = Afs.le32(b, at + 12), w = Afs.le32(b, at + 16);
		if (w <= 0 || h <= 0 || w > 8192 || h > 8192) return null;
		int pfFlags = Afs.le32(b, at + 80);
		int p = at + 128;
		BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		if ((pfFlags & 4) != 0) {
			int fc = fourCC(b, at);
			int kind = fc == 0x31545844 ? 1 : fc == 0x33545844 ? 3 : fc == 0x35545844 ? 5 : 0;
			if (kind == 0) return null;
			int bs = kind == 1 ? 8 : 16;
			int bw = (w + 3) / 4, bh = (h + 3) / 4;
			if (p + (long) bw * bh * bs > b.length) return null;
			int[] px = new int[16];
			for (int by = 0; by < bh; by++)
				for (int bx = 0; bx < bw; bx++) {
					int q = p + (by * bw + bx) * bs;
					int[] alpha = null;
					if (kind == 3) {
						alpha = new int[16];
						for (int i = 0; i < 16; i++) alpha[i] = ((b[q + i / 2] >> ((i % 2) * 4)) & 0xF) * 17;
						q += 8;
					} else if (kind == 5) {
						alpha = new int[16];
						int a0 = b[q] & 0xFF, a1 = b[q + 1] & 0xFF;
						int[] tab = new int[8];
						tab[0] = a0;
						tab[1] = a1;
						if (a0 > a1) for (int i = 1; i < 7; i++) tab[i + 1] = ((7 - i) * a0 + i * a1) / 7;
						else {
							for (int i = 1; i < 5; i++) tab[i + 1] = ((5 - i) * a0 + i * a1) / 5;
							tab[6] = 0;
							tab[7] = 255;
						}
						long bits = 0;
						for (int i = 0; i < 6; i++) bits |= (long) (b[q + 2 + i] & 0xFF) << (8 * i);
						for (int i = 0; i < 16; i++) alpha[i] = tab[(int) ((bits >> (3 * i)) & 7)];
						q += 8;
					}
					colourBlock(b, q, px, kind == 1);
					for (int i = 0; i < 16; i++) {
						int x = bx * 4 + i % 4, y = by * 4 + i / 4;
						if (x >= w || y >= h) continue;
						int c = px[i];
						if (alpha != null) c = (alpha[i] << 24) | (c & 0xFFFFFF);
						im.setRGB(x, y, c);
					}
				}
			return im;
		}
		int bits = Afs.le32(b, at + 88);
		if (bits != 32 || p + (long) w * h * 4 > b.length) return null;
		boolean hasAlpha = (pfFlags & 1) != 0;
		int rm = Afs.le32(b, at + 92), gm = Afs.le32(b, at + 96), bm = Afs.le32(b, at + 100), am = Afs.le32(b, at + 104);
		for (int y = 0; y < h; y++)
			for (int x = 0; x < w; x++) {
				int v = Afs.le32(b, p + (y * w + x) * 4);
				int c = (ch(v, rm) << 16) | (ch(v, gm) << 8) | ch(v, bm);
				c |= (hasAlpha && am != 0 ? ch(v, am) : 255) << 24;
				im.setRGB(x, y, c);
			}
		return im;
	}

	private static int ch(int v, int mask) {
		if (mask == 0) return 0;
		int sh = Integer.numberOfTrailingZeros(mask);
		int max = mask >>> sh;
		return (int) (((v & mask) >>> sh) * 255L / max);
	}

	private static void colourBlock(byte[] b, int q, int[] out, boolean dxt1) {
		int c0 = Afs.le16(b, q), c1 = Afs.le16(b, q + 2);
		int[] c = new int[4];
		c[0] = rgb565(c0);
		c[1] = rgb565(c1);
		if (c0 > c1 || !dxt1) {
			c[2] = mix(c[0], c[1], 2, 1, 3);
			c[3] = mix(c[0], c[1], 1, 2, 3);
		} else {
			c[2] = mix(c[0], c[1], 1, 1, 2);
			c[3] = 0x00000000;
		}
		int idx = Afs.le32(b, q + 4);
		for (int i = 0; i < 16; i++) out[i] = c[(idx >> (2 * i)) & 3];
	}

	private static int rgb565(int v) {
		int r = (v >> 11) & 31, g = (v >> 5) & 63, bl = v & 31;
		return 0xFF000000 | ((r * 255 / 31) << 16) | ((g * 255 / 63) << 8) | (bl * 255 / 31);
	}

	private static int mix(int a, int b, int wa, int wb, int d) {
		int r = (((a >> 16) & 0xFF) * wa + ((b >> 16) & 0xFF) * wb) / d;
		int g = (((a >> 8) & 0xFF) * wa + ((b >> 8) & 0xFF) * wb) / d;
		int bl = ((a & 0xFF) * wa + (b & 0xFF) * wb) / d;
		return 0xFF000000 | (r << 16) | (g << 8) | bl;
	}

	/** Uncompressed A8R8G8B8 DDS with a full (or the given) chain of mipmaps. */
	static byte[] encodeArgb(BufferedImage im, int mips) {
		int w = im.getWidth(), h = im.getHeight();
		int maxMips = 1;
		for (int x = Math.max(w, h); x > 1; x >>= 1) maxMips++;
		mips = Math.max(1, Math.min(mips, maxMips));
		int total = 0;
		for (int m = 0, mw = w, mh = h; m < mips; m++, mw = Math.max(1, mw / 2), mh = Math.max(1, mh / 2)) total += mw * mh * 4;
		byte[] o = new byte[128 + total];
		o[0] = 'D';
		o[1] = 'D';
		o[2] = 'S';
		o[3] = ' ';
		Afs.put32(o, 4, 124);
		Afs.put32(o, 8, DDSD_CAPS | DDSD_HEIGHT | DDSD_WIDTH | DDSD_PITCH | DDSD_PIXELFORMAT | (mips > 1 ? DDSD_MIPMAPCOUNT : 0));
		Afs.put32(o, 12, h);
		Afs.put32(o, 16, w);
		Afs.put32(o, 20, w * 4);
		Afs.put32(o, 28, mips > 1 ? mips : 0);
		Afs.put32(o, 76, 32);
		Afs.put32(o, 80, 0x41); // RGB | ALPHAPIXELS
		Afs.put32(o, 88, 32);
		Afs.put32(o, 92, 0x00FF0000);
		Afs.put32(o, 96, 0x0000FF00);
		Afs.put32(o, 100, 0x000000FF);
		Afs.put32(o, 104, 0xFF000000);
		Afs.put32(o, 108, 0x1000 | (mips > 1 ? 0x400008 : 0)); // TEXTURE (| MIPMAP | COMPLEX)
		int p = 128;
		BufferedImage cur = im;
		for (int m = 0; m < mips; m++) {
			int mw = cur.getWidth(), mh = cur.getHeight();
			for (int y = 0; y < mh; y++)
				for (int x = 0; x < mw; x++) {
					Afs.put32(o, p, cur.getRGB(x, y));
					p += 4;
				}
			if (m + 1 < mips) cur = WeImage.scaled(cur, Math.max(1, mw / 2), Math.max(1, mh / 2));
		}
		return o;
	}
}
