import editor.*;
import java.awt.image.BufferedImage;
import java.io.File;

/** args: a scratch game folder whose pack has emblem 2240 as _r and _f, 0001 as _r, and nothing for 2241 / 0002. */
public class UnlicensedEmblemTest {
	static boolean failed;
	static void check(boolean ok, String msg) {
		System.out.println((ok ? "OK   " : "FAIL ") + msg);
		if (!ok) failed = true;
	}

	public static void main(String[] args) throws Exception {
		File game = new File(args[0]);
		BufferedImage red = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) red.setRGB(x, y, 0xFFFF0000);

		EmblemPack p = new EmblemPack(game);
		check(p.pack.name(p.emblemItem(2240)).endsWith("_f"), "_f wins over a stale _r");
		check(p.pack.name(p.emblemItem(1)).endsWith("_r"), "licensed team keeps _r");
		p.setEmblem(2240, red);
		p.setEmblem(2241, red);
		p.setEmblem(2, red);
		p = new EmblemPack(game);
		check((p.image(p.emblemItem(2240)).getRGB(64, 64) & 0xFFFFFF) == 0xFF0000, "_f item replaced");
		check(p.pack.find("emblem_8080_2241_f") >= 0 && p.pack.find("emblem_8080_2241_r") < 0, "new fictional emblem is _f");
		check(p.pack.find("emblem_8080_0002_r") >= 0 && p.pack.find("emblem_8080_0002_f") < 0, "new licensed emblem is _r");
		if (failed) System.exit(1);
	}
}
