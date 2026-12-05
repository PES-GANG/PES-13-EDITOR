import editor.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.*;
import javax.imageio.ImageIO;

/** java -cp build/classes:build/tests Emblems <game folder with Server\Files\img\dt0f.img\..._2739.bin> <EDIT.bin> <out dir> */
public class Emblems {
	static boolean failed;
	static void check(boolean ok, String s) { System.out.println((ok ? "OK   " : "FAIL ") + s); if (!ok) failed = true; }
	public static void main(String[] a) throws Exception {
		File game = new File(a[0]);
		EmblemPack ep = new EmblemPack(game);
		System.out.println("pack " + ep.img + " from " + ep.source + ": items " + ep.pack.count() + ", emblems " + ep.count("emblem_") + ", flags " + ep.count("flag_"));
		check(ep.source.getName().equals("emblemas y logos_2739.bin"), "the file kitserver uses (not the '- copia')");
		EditFile f = EditFile.load(new File(a[1]));
		int with = 0; List<String> without = new ArrayList<String>();
		for (Team t : f.teams) { if (ep.emblemItem(t.id) >= 0) with++; else if (without.size() < 15) without.add(t.id + " " + t.getName()); }
		System.out.println("teams with emblem " + with + "/" + f.teams.size() + "; without e.g. " + without);
		// contact sheet of some emblems
		int[] ids = { 101, 108, 109, 47, 2209, 4083, 4084, 4085, 1, 50, 3029, 2483 };
		BufferedImage sheet = new BufferedImage(ids.length * 132, 150, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = sheet.createGraphics(); g.setColor(java.awt.Color.GRAY); g.fillRect(0, 0, sheet.getWidth(), 150);
		for (int i = 0; i < ids.length; i++) {
			int k = ep.emblemItem(ids[i]);
			BufferedImage im = ep.image(k);
			if (im != null) g.drawImage(im, i * 132 + 2, 2, 128, 128, null);
			Team t = f.teamById.get(ids[i]);
			g.setColor(java.awt.Color.WHITE); g.drawString(ids[i] + " " + (t == null ? "?" : t.getName()), i * 132 + 2, 145);
		}
		ImageIO.write(sheet, "png", new File(a[2], "emblems_sheet.png"));
		// import over Arsenal (101) and add one for a team without emblem
		int k101 = ep.emblemItem(101);
		byte[] before = ep.texture(k101);
		BufferedImage red = new BufferedImage(300, 300, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D rg = red.createGraphics(); rg.setColor(java.awt.Color.RED); rg.fillOval(20, 20, 260, 260); rg.dispose();
		int itemsBefore = ep.pack.count();
		File out = ep.setEmblem(101, red);
		int newId = 0; for (Team t : f.teams) if (ep.emblemItem(t.id) < 0) { newId = t.id; break; }
		ep.setEmblem(newId, red);
		byte[] fileBytes = Files.readAllBytes(out.toPath());
		check(fileBytes[1] == 1 && fileBytes[2] == 0, "outer header kept (stored WESYS 00 01 00)");
		EmblemPack ep2 = new EmblemPack(game);
		int k = ep2.emblemItem(101);
		byte[] rawItem = ep2.pack.item(k);
		check(rawItem[0] == 0 && rawItem[1] == 0 && rawItem[2] == 1 && rawItem[3] == 'W', "item compressed like the others (00 00 01 WESYS)");
		check(WeImage.describe(ep2.texture(k)).equals(WeImage.describe(before)), "same format " + WeImage.describe(before));
		BufferedImage got = ep2.image(k);
		check((got.getRGB(128, 128) & 0xFFFFFF) == 0xFF0000 && (got.getRGB(1, 1) >>> 24) == 0, "Arsenal emblem is now the red circle");
		check(ep2.pack.count() == itemsBefore + 1 && ep2.emblemItem(newId) >= 0, "emblem added for team " + newId + " (" + ep2.pack.name(ep2.emblemItem(newId)) + ")");
		boolean others = true;
		EmblemPack orig = null;
		TexContainer o = TexContainer.parse(Afs.unpack(Files.readAllBytes(new File(game, "Server/Files/img/dt0f.img/emblemas y logos_2739 - copia.bin").toPath())));
		for (int i = 0; i < o.count(); i++) { if (i == k101) continue; others &= Arrays.equals(o.item(i), ep2.pack.item(i)) && o.name(i).equals(ep2.pack.name(i)); }
		check(others, "all other " + (o.count() - 1) + " items and names unchanged");
		File[] baks = new File(game, "Server/editor-backups/dt0f.img").listFiles();
		check(baks != null && baks.length == 1 && !new File(game, "Server/Files/img/dt0f.img").list()[0].contains(".bak"), "backup outside the afs2fs folder: " + (baks == null ? null : baks[0].getName()));
		File r = ep2.afs2fs.remove("dt0f.img", 2739);
		check(Arrays.equals(Files.readAllBytes(r.toPath()), Files.readAllBytes(baks[0].toPath())), "restore puts the patch's file back");
		System.out.println(failed ? "SOME CHECKS FAILED" : "ALL CHECKS PASSED");
	}
}
