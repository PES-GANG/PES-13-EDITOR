import editor.*;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;

/**
 * Verifies LeagueData: competition names, ball IDs, league team structure in EDIT.bin,
 * and competition logos in dt04.img (read + afs2fs write/restore round-trip in a temp folder).
 */
public class LeaguesTest {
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

		// 1. All 29 logos decode in OG and Modded
		int ogLogos = 0, modLogos = 0, expected = 0;
		for (LeagueData.Entry e : LeagueData.ENTRIES) {
			if (e.logoEntry < 0) continue;
			expected++;
			if (LeagueData.loadLogoImage(ogGame, e.logoEntry, null) != null) ogLogos++;
			if (LeagueData.loadLogoImage(modGame, e.logoEntry, null) != null) modLogos++;
		}
		check(ogLogos == expected, "OG decodes all " + ogLogos + "/" + expected + " competition logos from dt04.img");
		check(modLogos == expected, "Modded decodes all " + modLogos + "/" + expected + " competition logos");

		// 2. Modded EDIT.bin edited competition names
		EditFile mf = EditFile.load(modEdit);
		LeagueData md = new LeagueData(mf);
		check("PREMIER LEAGUE".equals(md.getEditedName(LeagueData.ENTRIES[0])), "Modded slot 0 = PREMIER LEAGUE");
		check("BUNDESLIGA".equals(md.getEditedName(LeagueData.ENTRIES[7])), "Modded PES League = BUNDESLIGA");

		// 3. Edit name, ball ID, and swap teams between leagues on a temp copy of OG EDIT.bin
		File tmpEdit = File.createTempFile("og-leagues", ".bin");
		try {
			Files.copy(ogEdit.toPath(), tmpEdit.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			EditFile ef = EditFile.load(tmpEdit);
			LeagueData ld = new LeagueData(ef);
			LeagueData.Entry prem = LeagueData.ENTRIES[0];
			LeagueData.Entry d2 = LeagueData.ENTRIES[8];
			int idPrem0 = ld.teamIdAt(prem, 0);
			int idD20 = ld.teamIdAt(d2, 0);
			ld.setName(prem, "PREMIER LEAGUE");
			ld.setBallId(prem, 49);
			ld.swapTeams(prem, 0, d2, 0);
			ef.save(tmpEdit, false);

			EditFile ef2 = EditFile.load(tmpEdit);
			LeagueData ld2 = new LeagueData(ef2);
			check("PREMIER LEAGUE".equals(ld2.getEditedName(prem)), "Saved competition name persists");
			check(ld2.getBallId(prem) == 49, "Saved competition ball ID persists");
			check(ld2.teamIdAt(prem, 0) == idD20 && ld2.teamIdAt(d2, 0) == idPrem0, "Swapped teams between leagues persist");
		} finally {
			tmpEdit.delete();
		}

		// 4. Logo import & restore round-trip via afs2fs in temp game dir
		File tmpGame = Files.createTempDirectory("pes13-league-logo-test").toFile();
		try {
			File imgDir = new File(tmpGame, "img");
			imgDir.mkdirs();
			Files.copy(new File(ogGame, "img/dt04.img").toPath(), new File(imgDir, "dt04.img").toPath());
			File ksDir = new File(tmpGame, "kitserver");
			ksDir.mkdirs();
			Files.write(new File(ksDir, "config.txt").toPath(), "[afs2fs]\nimg.dir = \"example-root\"\n".getBytes("UTF-8"));

			BufferedImage img = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = img.createGraphics();
			g.setColor(Color.BLUE);
			g.fillRect(40, 40, 176, 176);
			g.dispose();

			File out = LeagueData.importLogo(tmpGame, LeagueData.ENTRIES[0], img);
			check(out.isFile() && out.getName().endsWith("_45.bin"), "afs2fs wrote " + out.getName());
			boolean[] ov = new boolean[1];
			BufferedImage back = LeagueData.loadLogoImage(tmpGame, 45, ov);
			check(ov[0] && back != null && (back.getRGB(back.getWidth() / 2, back.getHeight() / 2) & 0xFF) > 200,
					"Reloaded logo reads afs2fs override with blue center");

			LeagueData.restoreLogo(tmpGame, 45);
			LeagueData.loadLogoImage(tmpGame, 45, ov);
			check(!ov[0], "Restore logo removes afs2fs override");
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
