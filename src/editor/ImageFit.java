package editor;

import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;

/**
 * Prepares a PNG to be an emblem or a competition logo: removes a flat background, trims the empty margins and
 * centres the result, without stretching, in a transparent square. Not for kits, flags or other textures.
 */
public class ImageFit {
	public static final int SIZE = 256;
	private static final int TOLERANCE = 32;

	/** The image without its flat background; the same object when it has none or is already transparent. */
	public static BufferedImage removeBackground(BufferedImage src) {
		int w = src.getWidth(), h = src.getHeight();
		int[] p = src.getRGB(0, 0, w, h, null, 0, w);
		int[] border = new int[2 * w + 2 * h];
		int n = 0;
		for (int x = 0; x < w; x++) {
			border[n++] = x;
			border[n++] = (h - 1) * w + x;
		}
		for (int y = 0; y < h; y++) {
			border[n++] = y * w;
			border[n++] = y * w + w - 1;
		}
		int clear = 0;
		for (int i : border) if ((p[i] >>> 24) < 16) clear++;
		if (clear > border.length / 10) return src;
		// the background colour: the corner most of the border looks like
		int bg = 0, best = -1;
		for (int corner : new int[] { 0, w - 1, (h - 1) * w, h * w - 1 }) {
			int like = 0;
			for (int i : border) if (distance(p[i], p[corner]) <= TOLERANCE) like++;
			if (like > best) {
				best = like;
				bg = p[corner];
			}
		}
		if (best < border.length * 6 / 10) return src;
		boolean[] out = new boolean[w * h];
		int[] stack = new int[w * h];
		int top = 0, left = w * h;
		for (int i : border) {
			if (!out[i] && distance(p[i], bg) <= TOLERANCE) {
				out[i] = true;
				stack[top++] = i;
			}
		}
		while (top > 0) {
			int i = stack[--top];
			left--;
			int x = i % w;
			int[] next = { x > 0 ? i - 1 : -1, x < w - 1 ? i + 1 : -1, i - w, i + w };
			for (int j : next) {
				if (j >= 0 && j < w * h && !out[j] && distance(p[j], bg) <= TOLERANCE) {
					out[j] = true;
					stack[top++] = j;
				}
			}
		}
		if (left < w * h / 100) return src; // nothing but background
		for (int i = 0; i < p.length; i++) if (out[i]) p[i] &= 0x00FFFFFF;
		BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		im.setRGB(0, 0, w, h, p, 0, w);
		return im;
	}

	private static int distance(int a, int b) {
		return Math.max(Math.abs((a >> 16 & 255) - (b >> 16 & 255)),
				Math.max(Math.abs((a >> 8 & 255) - (b >> 8 & 255)), Math.abs((a & 255) - (b & 255))));
	}

	/** Trims the transparent margins and centres the image in a SIZE x SIZE transparent square, keeping its shape. */
	public static BufferedImage square(BufferedImage src) {
		int w = src.getWidth(), h = src.getHeight(), x0 = w, y0 = h, x1 = -1, y1 = -1;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				if ((src.getRGB(x, y) >>> 24) < 16) continue;
				x0 = Math.min(x0, x);
				x1 = Math.max(x1, x);
				y0 = Math.min(y0, y);
				y1 = Math.max(y1, y);
			}
		}
		if (x1 < 0) return src;
		int cw = x1 - x0 + 1, ch = y1 - y0 + 1;
		double scale = (double) SIZE / Math.max(cw, ch);
		int tw = Math.max(1, (int) Math.round(cw * scale)), th = Math.max(1, (int) Math.round(ch * scale));
		BufferedImage cut = draw(src.getSubimage(x0, y0, cw, ch), cw, ch, 0, 0, cw, ch);
		// halve step by step, so a big picture does not come out jagged
		while (cw / 2 >= tw && ch / 2 >= th) {
			cw /= 2;
			ch /= 2;
			cut = draw(cut, cw, ch, 0, 0, cw, ch);
		}
		return draw(cut, SIZE, SIZE, (SIZE - tw) / 2, (SIZE - th) / 2, tw, th);
	}

	private static BufferedImage draw(BufferedImage src, int cw, int ch, int x, int y, int w, int h) {
		BufferedImage im = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_ARGB_PRE);
		Graphics2D g = im.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.drawImage(src, x, y, w, h, null);
		g.dispose();
		BufferedImage out = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_ARGB);
		Graphics2D o = out.createGraphics();
		o.drawImage(im, 0, 0, null);
		o.dispose();
		return out;
	}

	/**
	 * The image to import: trimmed and fitted. When a background was removed, shows both results and lets the user
	 * choose. Returns null when cancelled.
	 */
	public static BufferedImage prepare(Component owner, BufferedImage src) {
		BufferedImage cut = removeBackground(src);
		BufferedImage kept = square(src);
		if (cut == src) return kept;
		BufferedImage clean = square(cut);
		JPanel p = new JPanel(new GridLayout(1, 2, 12, 0));
		p.add(preview("Without background", clean));
		p.add(preview("With background", kept));
		Object[] opts = { "Remove background", "Keep background", "Cancel" };
		int r = JOptionPane.showOptionDialog(owner, p, "Import image", JOptionPane.DEFAULT_OPTION,
				JOptionPane.PLAIN_MESSAGE, null, opts, opts[0]);
		return r == 0 ? clean : r == 1 ? kept : null;
	}

	private static JLabel preview(String text, BufferedImage im) {
		BufferedImage t = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = t.createGraphics();
		TextureBrowser.checker(g, SIZE, SIZE, 8);
		g.drawImage(im, 0, 0, null);
		g.dispose();
		JLabel l = new JLabel(text, new ImageIcon(t), JLabel.CENTER);
		l.setHorizontalTextPosition(JLabel.CENTER);
		l.setVerticalTextPosition(JLabel.BOTTOM);
		return l;
	}
}
