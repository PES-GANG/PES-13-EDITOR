import editor.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import javax.imageio.ImageIO;

/** java -cp build/classes:build/tests EditEmblemsTest <OG EDIT.bin> <patch EDIT.bin> <out dir> */
public class EditEmblemsTest {
	static boolean failed;
	static void check(boolean ok, String s) { System.out.println((ok ? "OK   " : "FAIL ") + s); if (!ok) failed = true; }
	public static void main(String[] a) throws Exception {
		EditFile m = EditFile.load(new File(a[1]));
		EditEmblems me = new EditEmblems(m);
		StringBuilder sb = new StringBuilder();
		for (Team t : m.teams) { int s = me.slotOf(t); if (s >= 0) sb.append(t.getName()).append('=').append(s).append(' '); }
		System.out.println("patch: edited emblems used " + me.usedSlots() + ": " + sb);
		check(me.slotOf(m.teamById.get(263)) == 0 && me.slotOf(m.teamById.get(4095)) == 34, "Osasuna slot 0, JD PATCH slot 34");
		Team rangers = null; for (Team t : m.teams) if (t.getName().equals("RANGERS")) rangers = t;
		check(rangers != null && me.gameEmblemOf(rangers) == 2251, "RANGERS shows the game emblem of team 2251");
		ImageIO.write(me.image(0), "png", new File(a[2], "edit_emblem_osasuna.png"));

		File tmp = File.createTempFile("original", ".bin");
		Files.copy(new File(a[0]).toPath(), tmp.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		EditFile f = EditFile.load(tmp);
		EditEmblems ee = new EditEmblems(f);
		check(ee.usedSlots() == 0, "original EDIT.bin: no edited emblems");
		BufferedImage src = ImageIO.read(new File(a[2], "edit_emblem_osasuna.png"));
		Team ire = f.teamById.get(1), chi = f.teamById.get(47);
		int s1 = ee.importFor(ire, src);
		BufferedImage grad = new BufferedImage(200, 200, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 200; y++) for (int x = 0; x < 200; x++) grad.setRGB(x, y, ((x + y) % 256 << 24) | (x << 16) | (y << 8) | 77);
		int s2 = ee.importFor(chi, grad);
		check(s1 == 0 && s2 == 1, "Ireland -> slot " + s1 + ", Chile -> slot " + s2);
		f.save(tmp, true);
		EditFile g = EditFile.load(tmp);
		EditEmblems ge = new EditEmblems(g);
		check(ge.slotOf(g.teamById.get(1)) == 0 && (ge.ref(g.teamById.get(1)) & 0x8000) != 0, "after save/reload Ireland points to edited emblem 0");
		int maxErr = 0; BufferedImage back = ge.image(0);
		for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) { int p = src.getRGB(x, y), q = back.getRGB(x, y); if ((p >>> 24) == 0 && (q >>> 24) == 0) continue; for (int k = 0; k < 32; k += 8) maxErr = Math.max(maxErr, Math.abs(((p >>> k) & 255) - ((q >>> k) & 255))); }
		check(maxErr <= 4, "pixels survive (6 bits per channel, max error " + maxErr + ")");
		ge.removeFrom(g.teamById.get(1));
		check(ge.gameEmblemOf(g.teamById.get(1)) == 1 && ge.isEmpty(0), "Use game emblem: back to its own, slot cleared");
		File team = File.createTempFile("chile", TeamIO.TEAM_EXT);
		TeamIO.exportTeam(g.teamById.get(47), null, team);
		TeamIO.importTeam(team, g.teamById.get(4), null, true, true, true);
		check(ge.slotOf(g.teamById.get(4)) >= 0 && ge.slotOf(g.teamById.get(4)) != ge.slotOf(g.teamById.get(47)), "exported team carries its emblem (Wales slot " + ge.slotOf(g.teamById.get(4)) + ")");
		System.out.println(failed ? "SOME CHECKS FAILED" : "ALL CHECKS PASSED");
	}
}
