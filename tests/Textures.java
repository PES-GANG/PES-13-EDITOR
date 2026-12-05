import editor.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.*;
import javax.imageio.ImageIO;

/** java -cp build/classes:build/tests Textures <game folder with img and kitserver\config.txt> : decode, round trip, afs2fs. */
public class Textures {
	static boolean failed;
	static void check(boolean ok, String s) { System.out.println((ok ? "OK   " : "FAIL ") + s); if (!ok) failed = true; }

	public static void main(String[] a) throws Exception {
		File game = new File(a[0]);
		for (String img : new String[] { "dt04.img", "dt06.img", "dt08.img", "dt0a.img", "dt0b.img", "dt0f.img" }) {
			Afs afs = new Afs(new File(game, "img/" + img));
			int tex = 0, dec = 0, enc = 0; Map<String, Integer> fmt = new TreeMap<String, Integer>();
			for (int i = 0; i < afs.count(); i++) {
				if (afs.size[i] == 0) continue;
				TexContainer c = TexContainer.parse(Afs.unpack(afs.raw(i)));
				if (c == null) continue;
				for (int k = 0; k < c.count(); k++) {
					byte[] it = c.item(k);
					if (!WeImage.isWe(it)) continue;
					tex++;
					String f = WeImage.describe(it).replaceAll("^\\d+x\\d+ ", "");
					fmt.put(f, fmt.containsKey(f) ? fmt.get(f) + 1 : 1);
					if (WeImage.decode(it) != null) dec++;
					if (WeImage.canEncode(it)) enc++;
				}
			}
			System.out.println(img + ": " + afs.count() + " entries, " + tex + " textures, decoded " + dec + ", importable " + enc + "  " + fmt);
		}
		// 8-bit round trip (dt04 entry 13 = LFP logo) through PNG
		Afs dt04 = new Afs(new File(game, "img/dt04.img"));
		TexContainer c = TexContainer.parse(Afs.unpack(dt04.raw(13)));
		byte[] it = c.item(0);
		BufferedImage im = WeImage.decode(it);
		File png = File.createTempFile("lfp", ".png");
		ImageIO.write(WeImage.indexed(it), "png", png);
		BufferedImage back = ImageIO.read(png);
		byte[] re = WeImage.encodeLike(it, back);
		BufferedImage im2 = WeImage.decode(re);
		check(same(im, im2) && re.length == it.length, "8-bit PNG round trip identical pixels, same size (" + it.length + ")");
		// 32-bit image with many colours into an 8-bit slot
		BufferedImage grad = new BufferedImage(300, 300, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 300; y++) for (int x = 0; x < 300; x++) grad.setRGB(x, y, (Math.min(255, x + y) << 24) | (x * 255 / 300 << 16) | (y * 255 / 300 << 8) | 128);
		long t0 = System.currentTimeMillis();
		byte[] q = WeImage.encodeLike(it, grad);
		check(WeImage.decode(q).getWidth() == 64 && maxErr(WeImage.scaled(grad, 64, 64), WeImage.decode(q)) < 40, "quantized gradient (" + (System.currentTimeMillis() - t0) + " ms, max error " + maxErr(WeImage.scaled(grad, 64, 64), WeImage.decode(q)) + ")");
		// WESYS pack/unpack
		byte[] p = Afs.pack(c.data);
		check(Arrays.equals(Afs.unpack(p), c.data), "WESYS pack/unpack");
		// DDS slot: resize item, other items and names intact
		Afs dt0f = new Afs(new File(game, "img/dt0f.img"));
		TexContainer d = TexContainer.parse(Afs.unpack(dt0f.raw(1692)));
		List<String> names = new ArrayList<String>(); List<byte[]> others = new ArrayList<byte[]>();
		for (int k = 0; k < d.count(); k++) { names.add(d.name(k)); others.add(d.item(k)); }
		byte[] dd = d.item(0);
		System.out.println("     dt0f 1692.0: " + WeImage.describe(dd) + " names " + names);
		BufferedImage dimg = WeImage.decode(dd);
		byte[] nd = WeImage.encodeLike(dd, dimg);
		d.replace(0, nd);
		TexContainer d2 = TexContainer.parse(d.data);
		boolean ok = d2 != null && d2.count() == names.size();
		for (int k = 1; ok && k < d2.count(); k++) ok = Arrays.equals(d2.item(k), others.get(k)) && d2.name(k).equals(names.get(k));
		check(ok && d2.name(0).equals(names.get(0)), "DDS item resized (" + dd.length + " -> " + nd.length + "), other items and names intact");
		check(same(dimg, WeImage.decode(d2.item(0))), "DDS re-encoded pixels identical");
		// afs2fs
		Afs2fs fs = new Afs2fs(game);
		File root = fs.writeRoot();
		check(root != null && root.getPath().endsWith("example-root"), "afs2fs root " + root);
		File out = fs.write("dt04.img", 13, "lfp", p);
		check(out.getName().equals("lfp_13.bin") && fs.override("dt04.img", 13).equals(out), "write " + out);
		TexContainer back2 = TexContainer.parse(Afs.unpack(Files.readAllBytes(out.toPath())));
		check(same(WeImage.decode(back2.item(0)), im), "afs2fs file decodes to the same texture");
		fs.remove("dt04.img", 13);
		check(fs.override("dt04.img", 13) == null, "restore removes it");
		System.out.println(failed ? "SOME CHECKS FAILED" : "ALL CHECKS PASSED");
	}

	static boolean same(BufferedImage a, BufferedImage b) {
		if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) return false;
		for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) {
			int p = a.getRGB(x, y), q = b.getRGB(x, y);
			if ((p >>> 24) == 0 && (q >>> 24) == 0) continue;
			if (p != q) return false;
		}
		return true;
	}

	static int maxErr(BufferedImage a, BufferedImage b) {
		int m = 0;
		for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) {
			int p = a.getRGB(x, y), q = b.getRGB(x, y);
			for (int s = 0; s < 32; s += 8) m = Math.max(m, Math.abs(((p >>> s) & 255) - ((q >>> s) & 255)));
		}
		return m;
	}
}
