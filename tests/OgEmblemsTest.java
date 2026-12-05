import editor.*;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Verifies EmblemPack on both the original game (dt04.img entry 77) and a patched game (dt0f.img entry 2739),
 * plus a write/read round-trip in a temporary folder without touching real game files.
 */
public class OgEmblemsTest {
	static boolean failed;
	static void check(boolean ok, String msg) {
		System.out.println((ok ? "OK   " : "FAIL ") + msg);
		if (!ok) failed = true;
	}

	public static void main(String[] args) throws Exception {
		File ogGame = new File(args[0]);
		File ogEdit = new File(args[1]);
		File modGame = new File(args[2]);
		File modEdit = new File(args[3]);

		// 1. Original game: dt04.img entry 77
		EmblemPack og = new EmblemPack(ogGame);
		System.out.println("OG pack: " + og.img + " #" + og.entry + " from " + og.source
				+ " (items=" + og.pack.count() + ", emblems=" + og.count("emblem_") + ", flags=" + og.count("flag_") + ")");
		check("dt04.img".equals(og.img) && og.entry == 77, "OG loads dt04.img entry 77");

		EditFile ef = EditFile.load(ogEdit);
		EditEmblems ee = new EditEmblems(ef);
		int withEmblem = 0, withFlag = 0, decodedOk = 0;
		List<String> neither = new ArrayList<String>();
		for (Team t : ef.teams) {
			int g = ee.gameEmblemOf(t);
			int k = og.emblemItem(g);
			int fl = og.flagItem(t.getShortName());
			if (k >= 0) {
				withEmblem++;
				if (og.image(k) != null) decodedOk++;
			}
			if (fl >= 0) withFlag++;
			if (k < 0 && fl < 0 && neither.size() < 15) neither.add(t.id + " " + t.getName() + " (" + t.getShortName() + ")");
		}
		System.out.println("OG teams: " + ef.teams.size() + ", with emblem=" + withEmblem
				+ " (decoded=" + decodedOk + "), with flag=" + withFlag + ", neither=" + neither);
		check(withEmblem >= 245 && decodedOk == withEmblem, "All " + withEmblem + " OG club emblems decode cleanly");
		check(withFlag >= 70, "OG national team flags found (" + withFlag + ")");

		// 2. Modded game: dt0f.img entry 2739 still takes priority
		EmblemPack mod = new EmblemPack(modGame);
		System.out.println("Modded pack: " + mod.img + " #" + mod.entry + " from " + mod.source
				+ " (items=" + mod.pack.count() + ", emblems=" + mod.count("emblem_") + ", flags=" + mod.count("flag_") + ")");
		check("dt0f.img".equals(mod.img) && mod.entry == 2739, "Modded still prioritizes dt0f.img entry 2739");
		EditFile mf = EditFile.load(modEdit);
		int modWith = 0;
		for (Team t : mf.teams) if (mod.emblemItem(t.id) >= 0) modWith++;
		check(modWith >= 350, "Modded teams with emblem: " + modWith + "/" + mf.teams.size());

		// 3. Write/read round-trip for dt04.img entry 77 in a temp game dir
		File tmpGame = Files.createTempDirectory("pes13-og-emblem-test").toFile();
		try {
			File imgDir = new File(tmpGame, "img");
			imgDir.mkdirs();
			Files.copy(new File(ogGame, "img/dt04.img").toPath(), new File(imgDir, "dt04.img").toPath());
			File ksDir = new File(tmpGame, "kitserver");
			ksDir.mkdirs();
			Files.write(new File(ksDir, "config.txt").toPath(), "[afs2fs]\nimg.dir = \"example-root\"\n".getBytes("UTF-8"));

			EmblemPack tp = new EmblemPack(tmpGame);
			int k108 = tp.emblemItem(108); // Barcelona
			check(k108 >= 0, "Barcelona (108) found in OG dt04.img #77 (" + tp.pack.name(k108) + ")");
			BufferedImage circle = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
			Graphics2D gr = circle.createGraphics();
			gr.setColor(Color.GREEN);
			gr.fillOval(10, 10, 108, 108);
			gr.dispose();
			File written = tp.setEmblem(108, circle);
			check(written.getName().equals("emblems_77.bin") && written.getParentFile().getName().equals("dt04.img"),
					"afs2fs writes to dt04.img/emblems_77.bin (" + written.getPath() + ")");
			byte[] raw = Files.readAllBytes(written.toPath());
			int u12 = (raw[12] & 0xFF) | ((raw[13] & 0xFF) << 8) | ((raw[14] & 0xFF) << 16) | ((raw[15] & 0xFF) << 24);
			check(raw[0] == 0 && raw[1] == 1 && raw[2] == 0 && u12 == 0, "WESYS stored header preserved (bytes 12..15 == 0)");

			EmblemPack tp2 = new EmblemPack(tmpGame);
			check(tp2.source.equals(written), "Reload reads afs2fs override " + written.getName());
			BufferedImage back = tp2.image(tp2.emblemItem(108));
			check(back != null && ((back.getRGB(64, 64) >> 8) & 0xFF) > 200 && (back.getRGB(0, 0) >>> 24) == 0,
					"Reloaded Barcelona emblem has green center and transparent corner");
		} finally {
			deleteRec(tmpGame);
		}

		if (failed) {
			System.out.println("SOME CHECKS FAILED");
			System.exit(1);
		}
		System.out.println("ALL CHECKS PASSED");
	}

	private static void deleteRec(File f) {
		if (f.isDirectory()) {
			File[] cs = f.listFiles();
			if (cs != null) for (File c : cs) deleteRec(c);
		}
		f.delete();
	}
}
