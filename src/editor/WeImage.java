package editor;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * PES 2013 "WE00" textures (see docs/10):
 * <pre>
 * "WE00" u16 0, u8 type, u8 bpp, u16 width, u16 height, u16 paletteOffset, u16 pixelOffset
 * type 3: bpp 8  = 256 x RGBA palette at 16, 1 byte per pixel at 0x410
 *         bpp 24 = RGB, bpp 32 = RGBA, pixels at 16
 * type 0, bpp 0xFF: a DDS file at 16 (u32 at 8 = its size)
 * </pre>
 * Rows go from top to bottom.
 */
public class WeImage {
	public static boolean isWe(byte[] b) {
		return b != null && b.length >= 16 && b[0] == 'W' && b[1] == 'E' && b[2] == '0' && b[3] == '0';
	}

	public static int type(byte[] b) {
		return b[6] & 0xFF;
	}

	public static int bpp(byte[] b) {
		return b[7] & 0xFF;
	}

	public static boolean isDds(byte[] b) {
		return isWe(b) && type(b) == 0 && b.length >= 16 + 128 && b[16] == 'D' && b[17] == 'D' && b[18] == 'S';
	}

	public static int width(byte[] b) {
		return isDds(b) ? Afs.le32(b, 16 + 16) : Afs.le16(b, 8);
	}

	public static int height(byte[] b) {
		return isDds(b) ? Afs.le32(b, 16 + 12) : Afs.le16(b, 10);
	}

	public static String describe(byte[] b) {
		if (!isWe(b)) return "not a texture";
		if (isDds(b)) return width(b) + "x" + height(b) + " DDS " + ddsFormat(b);
		return width(b) + "x" + height(b) + " " + bpp(b) + "-bit" + (bpp(b) == 8 ? " (256 colours)" : "");
	}

	/** Decoded image, or null for formats the editor does not read. */
	public static BufferedImage decode(byte[] b) {
		if (!isWe(b)) return null;
		if (isDds(b)) return Dds.decode(b, 16);
		if (type(b) != 3) return null;
		int w = Afs.le16(b, 8), h = Afs.le16(b, 10), po = Afs.le16(b, 12), px = Afs.le16(b, 14);
		if (w <= 0 || h <= 0) return null;
		BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		int bpp = bpp(b);
		if (bpp == 8) {
			if (px == 0) px = 16 + 1024;
			if (po == 0) po = 16;
			int[] pal = new int[256];
			for (int i = 0; i < 256; i++) {
				int a = po + 4 * i;
				pal[i] = ((b[a + 3] & 0xFF) << 24) | ((b[a] & 0xFF) << 16) | ((b[a + 1] & 0xFF) << 8) | (b[a + 2] & 0xFF);
			}
			if (px + (long) w * h > b.length) return null;
			for (int y = 0; y < h; y++)
				for (int x = 0; x < w; x++) im.setRGB(x, y, pal[b[px + y * w + x] & 0xFF]);
		} else if (bpp == 24 || bpp == 32) {
			int n = bpp / 8;
			if (px == 0) px = 16;
			if (px + (long) w * h * n > b.length) return null;
			for (int y = 0; y < h; y++)
				for (int x = 0; x < w; x++) {
					int a = px + (y * w + x) * n;
					int al = n == 4 ? b[a + 3] & 0xFF : 255;
					im.setRGB(x, y, (al << 24) | ((b[a] & 0xFF) << 16) | ((b[a + 1] & 0xFF) << 8) | (b[a + 2] & 0xFF));
				}
		} else return null;
		return im;
	}

	/**
	 * A new texture in the same format and size as the original, made from an image (scaled to the
	 * original size when it differs). 8-bit textures get a palette of at most 256 colours (with alpha).
	 */
	public static byte[] encodeLike(byte[] orig, BufferedImage src) {
		int w = width(orig), h = height(orig);
		BufferedImage im = scaled(src, w, h);
		if (isDds(orig)) {
			byte[] dds = Dds.encodeArgb(im, Math.max(1, Dds.mipCount(orig, 16)));
			byte[] o = new byte[16 + dds.length];
			System.arraycopy(orig, 0, o, 0, 16);
			Afs.put32(o, 8, dds.length);
			System.arraycopy(dds, 0, o, 16, dds.length);
			return o;
		}
		int bpp = bpp(orig);
		if (bpp == 8) {
			int[] argb = im.getRGB(0, 0, w, h, null, 0, w);
			int[] pal = new int[256];
			byte[] idx = quantize(argb, pal);
			byte[] o = new byte[16 + 1024 + w * h];
			System.arraycopy(orig, 0, o, 0, 8);
			Afs.put16(o, 8, w);
			Afs.put16(o, 10, h);
			Afs.put16(o, 12, 16);
			Afs.put16(o, 14, 16 + 1024);
			for (int i = 0; i < 256; i++) {
				int c = pal[i], a = 16 + 4 * i;
				o[a] = (byte) (c >> 16);
				o[a + 1] = (byte) (c >> 8);
				o[a + 2] = (byte) c;
				o[a + 3] = (byte) (c >>> 24);
			}
			System.arraycopy(idx, 0, o, 16 + 1024, idx.length);
			return o;
		}
		int n = bpp / 8;
		byte[] o = new byte[16 + w * h * n];
		System.arraycopy(orig, 0, o, 0, 16);
		for (int y = 0; y < h; y++)
			for (int x = 0; x < w; x++) {
				int c = im.getRGB(x, y), a = 16 + (y * w + x) * n;
				o[a] = (byte) (c >> 16);
				o[a + 1] = (byte) (c >> 8);
				o[a + 2] = (byte) c;
				if (n == 4) o[a + 3] = (byte) (c >>> 24);
			}
		return o;
	}

	public static boolean canEncode(byte[] orig) {
		if (!isWe(orig)) return false;
		if (isDds(orig)) return Dds.decode(orig, 16) != null;
		return type(orig) == 3 && (bpp(orig) == 8 || bpp(orig) == 24 || bpp(orig) == 32);
	}

	static String ddsFormat(byte[] b) {
		return Dds.formatName(b, 16);
	}

	public static BufferedImage scaled(BufferedImage src, int w, int h) {
		BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		if (src.getWidth() == w && src.getHeight() == h) { // exact copy (drawImage would change semi-transparent colours)
			im.setRGB(0, 0, w, h, src.getRGB(0, 0, w, h, null, 0, w), 0, w);
			return im;
		}
		Graphics2D g = im.createGraphics();
		{
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		}
		g.drawImage(src, 0, 0, w, h, null);
		g.dispose();
		return im;
	}

	/** An 8-bit PNG with the same palette (keeps exact colours when exporting a 256-colour texture). */
	public static BufferedImage indexed(byte[] b) {
		if (!isWe(b) || type(b) != 3 || bpp(b) != 8) return null;
		int w = Afs.le16(b, 8), h = Afs.le16(b, 10), po = Afs.le16(b, 12), px = Afs.le16(b, 14);
		if (po == 0) po = 16;
		if (px == 0) px = 16 + 1024;
		byte[] r = new byte[256], g = new byte[256], bl = new byte[256], a = new byte[256];
		for (int i = 0; i < 256; i++) {
			r[i] = b[po + 4 * i];
			g[i] = b[po + 4 * i + 1];
			bl[i] = b[po + 4 * i + 2];
			a[i] = b[po + 4 * i + 3];
		}
		IndexColorModel cm = new IndexColorModel(8, 256, r, g, bl, a);
		BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_INDEXED, cm);
		byte[] pix = new byte[w * h];
		System.arraycopy(b, px, pix, 0, pix.length);
		im.getRaster().setDataElements(0, 0, w, h, pix);
		return im;
	}

	/** The same 8-bit texture with at most n colours (weighted k-means over its palette), or null if not 8-bit. */
	public static byte[] reduceColours(byte[] we, int n) {
		if (!isWe(we) || type(we) != 3 || bpp(we) != 8) return null;
		int po = Afs.le16(we, 12) == 0 ? 16 : Afs.le16(we, 12), px = Afs.le16(we, 14) == 0 ? 16 + 1024 : Afs.le16(we, 14);
		int[] count = new int[256];
		for (int p = px; p < we.length; p++) count[we[p] & 0xFF]++;
		double[][] v = new double[256][4];
		int first = 0;
		for (int i = 0; i < 256; i++) {
			double a = (we[po + 4 * i + 3] & 0xFF);
			for (int c = 0; c < 3; c++) v[i][c] = (we[po + 4 * i + c] & 0xFF) * a / 255;
			v[i][3] = a;
			if (count[i] > count[first]) first = i;
		}
		double[][] centre = new double[n][];
		centre[0] = v[first].clone();
		for (int j = 1; j < n; j++) {
			int best = first;
			double bestD = -1;
			for (int i = 0; i < 256; i++) {
				if (count[i] == 0) continue;
				double near = Double.MAX_VALUE;
				for (int q = 0; q < j; q++) near = Math.min(near, distance(v[i], centre[q]));
				if (near * Math.sqrt(count[i]) > bestD) {
					bestD = near * Math.sqrt(count[i]);
					best = i;
				}
			}
			centre[j] = v[best].clone();
		}
		int[] map = new int[256];
		for (int pass = 0; pass < 30; pass++) {
			double[][] sum = new double[n][5];
			for (int i = 0; i < 256; i++) {
				if (count[i] == 0) continue;
				for (int j = 1, q = map[i] = 0; j < n; j++) {
					if (distance(v[i], centre[j]) < distance(v[i], centre[q])) map[i] = q = j;
				}
				for (int c = 0; c < 4; c++) sum[map[i]][c] += v[i][c] * count[i];
				sum[map[i]][4] += count[i];
			}
			for (int j = 0; j < n; j++) {
				if (sum[j][4] > 0) for (int c = 0; c < 4; c++) centre[j][c] = sum[j][c] / sum[j][4];
			}
		}
		byte[] o = we.clone();
		java.util.Arrays.fill(o, po, po + 1024, (byte) 0);
		for (int j = 0; j < n; j++) { // each group takes the real colour closest to its centre
			int best = -1;
			for (int i = 0; i < 256; i++) {
				if (count[i] > 0 && map[i] == j && (best < 0 || distance(v[i], centre[j]) < distance(v[best], centre[j]))) best = i;
			}
			if (best >= 0) System.arraycopy(we, po + 4 * best, o, po + 4 * j, 4);
		}
		for (int p = px; p < we.length; p++) o[p] = (byte) map[we[p] & 0xFF];
		return o;
	}

	private static double distance(double[] a, double[] b) {
		double d = 0;
		for (int c = 0; c < 4; c++) d += (a[c] - b[c]) * (a[c] - b[c]);
		return d;
	}

	// ------------------------------------------------------------ quantizer
	/** Median cut over ARGB: fills pal (256 entries) and returns one index per pixel. */
	static byte[] quantize(int[] argb, int[] pal) {
		final Map<Integer, Integer> count = new HashMap<Integer, Integer>();
		for (int c : argb) {
			if ((c >>> 24) == 0) c = 0; // all fully transparent pixels are one colour
			Integer k = count.get(c);
			count.put(c, k == null ? 1 : k + 1);
		}
		if (count.size() > 32768) { // photos: build the palette from 5 bits per channel
			Map<Integer, Integer> red = new HashMap<Integer, Integer>();
			for (Map.Entry<Integer, Integer> e : count.entrySet()) {
				int c = e.getKey() & 0xF8F8F8F8;
				Integer k = red.get(c);
				red.put(c, (k == null ? 0 : k) + e.getValue());
			}
			count.clear();
			count.putAll(red);
		}
		List<Integer> colours = new ArrayList<Integer>(count.keySet());
		int[] used;
		if (colours.size() <= 256) {
			used = new int[colours.size()];
			for (int i = 0; i < used.length; i++) used[i] = colours.get(i);
		} else {
			List<List<Integer>> boxes = new ArrayList<List<Integer>>();
			boxes.add(colours);
			while (boxes.size() < 256) {
				int best = -1, bestRange = -1, bestCh = 0;
				for (int i = 0; i < boxes.size(); i++) {
					List<Integer> bx = boxes.get(i);
					if (bx.size() < 2) continue;
					for (int ch = 0; ch < 4; ch++) {
						int lo = 255, hi = 0;
						for (int c : bx) {
							int v = (c >>> (8 * ch)) & 0xFF;
							lo = Math.min(lo, v);
							hi = Math.max(hi, v);
						}
						if (hi - lo > bestRange) {
							bestRange = hi - lo;
							best = i;
							bestCh = ch;
						}
					}
				}
				if (best < 0 || bestRange == 0) break;
				final int sh = 8 * bestCh;
				List<Integer> bx = boxes.remove(best);
				Collections.sort(bx, new Comparator<Integer>() {
					public int compare(Integer a, Integer b) {
						return ((a >>> sh) & 0xFF) - ((b >>> sh) & 0xFF);
					}
				});
				long total = 0;
				for (int c : bx) total += count.get(c);
				long acc = 0;
				int cut = 1;
				for (int i = 0; i < bx.size() - 1; i++) {
					acc += count.get(bx.get(i));
					if (acc * 2 >= total) {
						cut = i + 1;
						break;
					}
					cut = i + 1;
				}
				boxes.add(new ArrayList<Integer>(bx.subList(0, cut)));
				boxes.add(new ArrayList<Integer>(bx.subList(cut, bx.size())));
			}
			used = new int[boxes.size()];
			for (int i = 0; i < used.length; i++) {
				long a = 0, r = 0, g = 0, b = 0, n = 0;
				for (int c : boxes.get(i)) {
					int k = count.get(c);
					a += ((c >>> 24) & 0xFF) * (long) k;
					r += ((c >> 16) & 0xFF) * (long) k;
					g += ((c >> 8) & 0xFF) * (long) k;
					b += (c & 0xFF) * (long) k;
					n += k;
				}
				used[i] = (int) ((a / n) << 24 | (r / n) << 16 | (g / n) << 8 | (b / n));
			}
		}
		for (int i = 0; i < 256; i++) pal[i] = i < used.length ? used[i] : 0;
		Map<Integer, Integer> nearest = new HashMap<Integer, Integer>();
		byte[] idx = new byte[argb.length];
		for (int p = 0; p < argb.length; p++) {
			int c = argb[p];
			if ((c >>> 24) == 0) c = 0;
			Integer k = nearest.get(c);
			if (k == null) {
				int bi = 0;
				long bd = Long.MAX_VALUE;
				for (int i = 0; i < used.length; i++) {
					long d = dist(c, used[i]);
					if (d < bd) {
						bd = d;
						bi = i;
					}
				}
				k = bi;
				nearest.put(c, k);
			}
			idx[p] = (byte) (int) k;
		}
		return idx;
	}

	private static long dist(int a, int b) {
		long d = 0;
		for (int s = 0; s < 32; s += 8) {
			int x = ((a >>> s) & 0xFF) - ((b >>> s) & 0xFF);
			d += (long) x * x * (s == 24 ? 2 : 1);
		}
		return d;
	}
}
